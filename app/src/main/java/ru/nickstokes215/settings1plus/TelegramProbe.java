package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Проверка Telegram из процесса модуля. Секрет прокси лежит только в приватном файле,
 * в TargetStore и в журнал не пишется.
 */
public final class TelegramProbe {

    private static final String PREF = "tg_private_proxy_prefs";
    private static final String DC4 = "149.154.167.91";
    private static final String DC2 = "149.154.167.51";
    private static final Pattern LINK = Pattern.compile(
            "(?:tg://proxy\\?[^\\s\"'<>]+|https://t\\.me/proxy\\?[^\\s\"'<>]+"
                    + "|tg://socks\\?[^\\s\"'<>]+|https://t\\.me/socks\\?[^\\s\"'<>]+"
                    + "|socks5://[^\\s\"'<>]+)",
            Pattern.CASE_INSENSITIVE);

    private TelegramProbe() {
    }

    public static SharedPreferences store(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static String savedRaw(Context ctx) {
        return store(ctx).getString("raw", "");
    }

    public static void saveRaw(Context ctx, String raw) {
        store(ctx).edit().putString("raw", raw == null ? "" : raw.trim()).commit();
    }

    public static String mode(Context ctx) {
        String mode = store(ctx).getString("mode", "auto");
        if ("proxy".equals(mode) || "direct".equals(mode)) {
            return mode;
        }
        return "auto";
    }

    public static void saveMode(Context ctx, String mode) {
        store(ctx).edit().putString("mode", mode == null ? "auto" : mode).commit();
    }

    public static String sources(Context ctx) {
        String raw = store(ctx).getString("sources", "");
        if (raw != null && raw.trim().length() > 0) {
            return raw;
        }
        return "https://raw.githubusercontent.com/hookzof/socks5_list/master/tg/mtproto.json";
    }

    public static void saveSources(Context ctx, String raw) {
        store(ctx).edit().putString("sources", raw == null ? "" : raw.trim()).commit();
    }

    public static final class Proxy {
        public String type = "";
        public String host = "";
        public int port;
        public String user = "";
        public String pass = "";
        public String secret = "";
        public boolean local;
        public String uri = "";
    }

    public static Proxy parse(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.length() == 0) {
            return null;
        }
        Proxy proxy = new Proxy();
        proxy.uri = text;
        try {
            if (text.regionMatches(true, 0, "socks5://", 0, 9)) {
                return socksUrl(text);
            }
            if (text.contains("://") || text.startsWith("tg:")) {
                Uri uri = Uri.parse(text.replace("tg://", "https://tg/"));
                String host = query(uri, "server");
                if (host.length() == 0) {
                    host = query(uri, "host");
                }
                String port = query(uri, "port");
                proxy.host = host;
                proxy.port = port.length() == 0 ? 0 : Integer.parseInt(port);
                proxy.user = query(uri, "user");
                proxy.pass = query(uri, "pass");
                proxy.secret = query(uri, "secret");
                String low = text.toLowerCase(Locale.US);
                if (low.contains("socks")) {
                    proxy.type = "SOCKS5";
                } else {
                    proxy.type = "MTProto";
                }
            } else {
                String[] parts = text.split(":");
                if (parts.length < 2) {
                    return null;
                }
                proxy.host = parts[0].trim();
                proxy.port = Integer.parseInt(parts[1].trim());
                proxy.type = "MTProto";
            }
        } catch (Throwable t) {
            return null;
        }
        if (proxy.host.length() == 0 || proxy.port < 1 || proxy.port > 65535) {
            return null;
        }
        String host = proxy.host.toLowerCase(Locale.US);
        proxy.local = "127.0.0.1".equals(host) || "localhost".equals(host) || "::1".equals(host);
        if (proxy.local) {
            proxy.type = "tg-ws-proxy";
        }
        return proxy;
    }

    private static Proxy socksUrl(String text) {
        Proxy proxy = new Proxy();
        proxy.type = "SOCKS5";
        proxy.uri = text;
        String rest = text.substring(9);
        String auth = "";
        int at = rest.lastIndexOf('@');
        if (at >= 0) {
            auth = rest.substring(0, at);
            rest = rest.substring(at + 1);
        }
        int colon = rest.lastIndexOf(':');
        if (colon < 1) {
            return null;
        }
        proxy.host = rest.substring(0, colon);
        proxy.port = Integer.parseInt(rest.substring(colon + 1));
        int sep = auth.indexOf(':');
        if (sep >= 0) {
            proxy.user = Uri.decode(auth.substring(0, sep));
            proxy.pass = Uri.decode(auth.substring(sep + 1));
        }
        return proxy;
    }

    private static String query(Uri uri, String key) {
        String value = uri.getQueryParameter(key);
        return value == null ? "" : value;
    }

    /** Середина хоста закрыта, пароль и секрет не показываются. */
    public static String mask(Proxy proxy) {
        if (proxy == null) {
            return "";
        }
        String host = proxy.host == null ? "" : proxy.host;
        String shown;
        if (proxy.local) {
            shown = host;
        } else if (host.length() <= 6) {
            shown = "***";
        } else {
            shown = host.substring(0, 3) + ".***." + host.substring(host.length() - 2);
        }
        return shown + ":" + proxy.port + " (" + proxy.type + ")";
    }

    public static String report(Context ctx) {
        Tr.attach(ctx);
        String mode = mode(ctx);
        Proxy proxy = parse(savedRaw(ctx));
        boolean wantProxy = "proxy".equals(mode) || ("auto".equals(mode) && proxy != null);
        if (wantProxy) {
            if (proxy == null) {
                return Tr.t("Telegram: в ссылке прокси не разобрать хост и порт");
            }
            return checkProxy(ctx, proxy);
        }
        return checkDirect(ctx);
    }

    private static String checkProxy(Context ctx, Proxy proxy) {
        String face = mask(proxy);
        if ("SOCKS5".equals(proxy.type)) {
            Hit hit = socksToDc(proxy);
            if ("AUTH".equals(hit.code)) {
                return Tr.t("Telegram: ошибка авторизации прокси (проверь логин и пароль)");
            }
            if ("UP".equals(hit.code)) {
                return Tr.t("Telegram: прокси работает") + " (SOCKS5 • " + face + ", DC " + hit.where
                        + " " + Tr.t("ок") + ", " + hit.ms + " " + Tr.t("мс") + ")";
            }
            if ("DC".equals(hit.code)) {
                return Tr.t("Telegram: прокси отвечает, но до дата-центра не дошёл") + " (" + face + ")";
            }
            return Tr.t("Telegram: прокси не отвечает") + " (SOCKS5 • " + face + ", "
                    + Tr.t("таймаут") + " " + hit.ms + " " + Tr.t("мс") + ")";
        }
        if (proxy.local) {
            Hit local = tcp(proxy.host, proxy.port, 2500);
            if (!"UP".equals(local.code)) {
                return Tr.t("Telegram: локальный прокси не запущен") + " (" + proxy.host + ":" + proxy.port + ")";
            }
            boolean ws = httpsOk(ctx, "https://kws4.web.telegram.org/apiws", null);
            boolean cf = httpsOk(ctx, "https://www.cloudflare.com/cdn-cgi/trace", null);
            if (ws || cf) {
                return Tr.t("Telegram: локальный порт открыт, внешний маршрут жив")
                        + " (" + face + (ws ? ", WS" : "") + (cf ? ", CF" : "") + ")";
            }
            return Tr.t("Telegram: локальный порт открыт, внешний WebSocket молчит") + " (" + face + ")";
        }
        if (proxy.secret.length() == 0) {
            return Tr.t("Telegram: у MTProto нет секрета") + " (" + face + ")";
        }
        byte[] secret = secretBytes(proxy.secret);
        if (secret == null) {
            return Tr.t("Telegram: секрет прокси не похож на MTProto") + " (" + face + ")";
        }
        if ((secret[0] & 0xFF) == 0xEE && secret.length > 17) {
            Hit tls = fakeTls(proxy, secret);
            if ("UP".equals(tls.code)) {
                return Tr.t("Telegram: прокси работает") + " (MTProto • " + face + ", Fake-TLS "
                        + Tr.t("ок") + ", " + tls.ms + " " + Tr.t("мс") + ")";
            }
            if ("HAND".equals(tls.code)) {
                return Tr.t("Telegram: прокси отклонил рукопожатие или его режет DPI") + " (" + face + ")";
            }
            return Tr.t("Telegram: прокси не отвечает") + " (MTProto • " + face + ")";
        }
        Hit tcp = tcp(proxy.host, proxy.port, 5000);
        if (!"UP".equals(tcp.code)) {
            return Tr.t("Telegram: прокси не отвечает") + " (MTProto • " + face + ")";
        }
        return Tr.t("Telegram: порт прокси открыт, ответ протокола не подтверждён")
                + " (" + face + ", TCP " + tcp.ms + " " + Tr.t("мс") + ")";
    }

    private static String checkDirect(Context ctx) {
        boolean vpn = vpnOn(ctx);
        Network net = vpn ? findVpn(ctx) : null;
        if (vpn && net == null) {
            return Tr.t("Telegram: VPN есть, но сокет к нему не привязался. Похоже на обход VPN.");
        }
        if (vpn) {
            try {
                Thread.sleep(3500L);
            } catch (InterruptedException ignored) {
            }
        }
        Hit dc = tcpBound(DC4, 443, 5000, net);
        if (!"UP".equals(dc.code)) {
            dc = tcpBound(DC2, 443, 5000, net);
            dc.where = "DC2";
        } else {
            dc.where = "DC4";
        }
        boolean api = httpsOk(ctx, "https://api.telegram.org/", net);
        boolean ws = httpsOk(ctx, "https://kws4.web.telegram.org/apiws", net);
        boolean dcOk = "UP".equals(dc.code);
        String key = vpn ? "tg_after" : "tg_before";
        store(ctx).edit().putString(key, (dcOk ? "dc" : "-") + (api ? "a" : "-") + (ws ? "w" : "-")).commit();
        String before = store(ctx).getString("tg_before", "");
        if (vpn) {
            if (dcOk && api) {
                return Tr.t("Telegram: доступен через VPN") + " (" + dc.where + " " + Tr.t("ок")
                        + ", API " + Tr.t("ок") + ", " + dc.ms + " " + Tr.t("мс") + ")";
            }
            if (!dcOk && ws) {
                return Tr.t("Telegram: дата-центры молчат, WebSocket жив. Сюда сядет tg-ws-proxy или прокси.");
            }
            if (before.startsWith("-") && (dcOk || api)) {
                return Tr.t("Telegram: без VPN не открывался, через VPN открылся");
            }
            return Tr.t("Telegram: VPN включён, но дата-центр и API всё равно молчат. Проверь, что модуль не исключён из туннеля.");
        }
        if (dcOk && api) {
            return Tr.t("Telegram: доступен и без VPN") + " (" + dc.where + " " + dc.ms + " " + Tr.t("мс") + ")";
        }
        if (!dcOk && ws) {
            return Tr.t("Telegram: прямые дата-центры молчат, WebSocket жив");
        }
        return Tr.t("Telegram: недоступен без VPN (обрыв или тишина, проверь прокси или VPN)");
    }

    public static ArrayList<Proxy> hunt(Context ctx) {
        ArrayList<Proxy> found = new ArrayList<Proxy>();
        String[] lines = sources(ctx).split("\\n");
        StringBuilder blob = new StringBuilder();
        for (int i = 0; i < lines.length && i < 6; i++) {
            String line = lines[i].trim();
            if (line.length() == 0 || line.startsWith("#")) {
                continue;
            }
            String text = fetch(line, 6000, 512 * 1024);
            if (text.length() > 0) {
                blob.append('\n').append(text);
            }
        }
        Matcher matcher = LINK.matcher(blob.toString());
        ArrayList<Proxy> candidates = new ArrayList<Proxy>();
        while (matcher.find() && candidates.size() < 25) {
            Proxy proxy = parse(matcher.group());
            if (proxy != null && !proxy.local) {
                candidates.add(proxy);
            }
        }
        final int[] running = new int[] {0};
        final Object gate = new Object();
        for (int i = 0; i < candidates.size(); i++) {
            final Proxy proxy = candidates.get(i);
            synchronized (gate) {
                while (running[0] >= 8) {
                    try {
                        gate.wait(400);
                    } catch (InterruptedException ignored) {
                    }
                }
                running[0]++;
            }
            new Thread(() -> {
                try {
                    long start = System.currentTimeMillis();
                    Hit hit = probeLive(proxy);
                    if ("UP".equals(hit.code)) {
                        synchronized (found) {
                            found.add(proxy);
                        }
                    }
                    if (hit.ms <= 0) {
                        hit.ms = (int) (System.currentTimeMillis() - start);
                    }
                    proxy.pass = Integer.toString(hit.ms);
                } catch (Throwable ignored) {
                } finally {
                    synchronized (gate) {
                        running[0]--;
                        gate.notifyAll();
                    }
                }
            }, "tg-hunt").start();
        }
        long until = System.currentTimeMillis() + 8000L;
        while (System.currentTimeMillis() < until) {
            synchronized (gate) {
                if (running[0] == 0) {
                    break;
                }
            }
            try {
                Thread.sleep(80);
            } catch (InterruptedException ignored) {
                break;
            }
        }
        Collections.sort(found, new Comparator<Proxy>() {
            @Override
            public int compare(Proxy a, Proxy b) {
                return latency(a) - latency(b);
            }
        });
        ArrayList<Proxy> top = new ArrayList<Proxy>();
        for (int i = 0; i < found.size() && top.size() < 5; i++) {
            top.add(found.get(i));
        }
        return top;
    }

    /** SOCKS5 до дата-центра. Для Fake-TLS — рукопожатие. Иначе только TCP: это не сессия MTProto. */
    private static Hit probeLive(Proxy proxy) {
        if ("SOCKS5".equals(proxy.type)) {
            return socksToDc(proxy);
        }
        byte[] secret = secretBytes(proxy.secret);
        if (secret != null && secret.length > 17 && (secret[0] & 0xFF) == 0xEE) {
            return fakeTls(proxy, secret);
        }
        return tcp(proxy.host, proxy.port, 2500);
    }

    private static int latency(Proxy proxy) {
        try {
            return Integer.parseInt(proxy.pass);
        } catch (Throwable ignored) {
            return 99999;
        }
    }

    public static String packageName(Context ctx) {
        String pkg = TargetStore.get(ctx, "vpn_tg_pkgs", "").trim();
        int cut = pkg.indexOf('\n');
        if (cut >= 0) {
            pkg = pkg.substring(0, cut).trim();
        }
        int comma = pkg.indexOf(',');
        if (comma >= 0) {
            pkg = pkg.substring(0, comma).trim();
        }
        return pkg;
    }

    public static String packageState(Context ctx, String pkg) {
        if (pkg == null || pkg.trim().length() == 0) {
            return Tr.t("клиент не выбран");
        }
        try {
            PackageManager pm = ctx.getPackageManager();
            int state = pm.getApplicationEnabledSetting(pkg);
            if (state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    || state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER) {
                return Tr.t("пакет установлен, но выключен");
            }
            pm.getPackageInfo(pkg, 0);
            return Tr.t("пакет установлен");
        } catch (Throwable ignored) {
            return Tr.t("пакет не найден");
        }
    }

    public static void openClient(Context ctx, String uri) {
        String pkg = packageName(ctx);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri == null || uri.length() == 0
                ? "tg://resolve" : uri));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (pkg.length() == 0) {
            try {
                ctx.startActivity(Intent.createChooser(intent, Tr.t("Открыть клиент")));
            } catch (Throwable ignored) {
            }
            return;
        }
        try {
            intent.setPackage(pkg);
            ctx.startActivity(intent);
        } catch (Throwable ignored) {
            try {
                intent.setPackage(null);
                ctx.startActivity(Intent.createChooser(intent, Tr.t("Открыть клиент")));
            } catch (Throwable ignored2) {
            }
        }
    }

    private static final class Hit {
        String code = "DOWN";
        int ms;
        String where = "DC4";
    }

    private static Hit tcp(String host, int port, int timeout) {
        return tcpBound(host, port, timeout, null);
    }

    private static Hit tcpBound(String host, int port, int timeout, Network net) {
        Hit hit = new Hit();
        long start = System.currentTimeMillis();
        Socket socket = null;
        try {
            socket = net != null ? net.getSocketFactory().createSocket() : new Socket();
            socket.connect(new InetSocketAddress(host, port), timeout);
            hit.code = "UP";
        } catch (Throwable ignored) {
            hit.code = "DOWN";
        } finally {
            hit.ms = (int) (System.currentTimeMillis() - start);
            if (socket != null) {
                try {
                    socket.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return hit;
    }

    private static Hit socksToDc(Proxy proxy) {
        Hit hit = new Hit();
        Socket socket = null;
        long start = System.currentTimeMillis();
        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(proxy.host, proxy.port), 5000);
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            InputStream in = socket.getInputStream();
            boolean auth = proxy.user.length() > 0 || proxy.pass.length() > 0;
            out.write(auth ? new byte[] {0x05, 0x01, 0x02} : new byte[] {0x05, 0x01, 0x00});
            out.flush();
            int ver = in.read();
            int method = in.read();
            if (ver != 0x05 || method == 0xFF) {
                hit.code = "DOWN";
                return hit;
            }
            if (method == 0x02) {
                byte[] user = proxy.user.getBytes(StandardCharsets.UTF_8);
                byte[] pass = proxy.pass.getBytes(StandardCharsets.UTF_8);
                byte[] greet = new byte[3 + user.length + pass.length];
                greet[0] = 0x01;
                greet[1] = (byte) user.length;
                System.arraycopy(user, 0, greet, 2, user.length);
                greet[2 + user.length] = (byte) pass.length;
                System.arraycopy(pass, 0, greet, 3 + user.length, pass.length);
                out.write(greet);
                out.flush();
                int a = in.read();
                int b = in.read();
                if (a != 0x01 || b != 0x00) {
                    hit.code = "AUTH";
                    return hit;
                }
            }
            if (!connectDc(out, in, DC4)) {
                if (!connectDc(out, in, DC2)) {
                    hit.code = "DC";
                    hit.where = "DC2";
                    return hit;
                }
                hit.where = "DC2";
            } else {
                hit.where = "DC4";
            }
            hit.code = "UP";
            return hit;
        } catch (Throwable ignored) {
            hit.code = "DOWN";
            return hit;
        } finally {
            hit.ms = (int) (System.currentTimeMillis() - start);
            if (socket != null) {
                try {
                    socket.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static boolean connectDc(OutputStream out, InputStream in, String host) throws Exception {
        byte[] ip = new byte[4];
        String[] parts = host.split("\\.");
        for (int i = 0; i < 4; i++) {
            ip[i] = (byte) Integer.parseInt(parts[i]);
        }
        byte[] req = new byte[] {0x05, 0x01, 0x00, 0x01, ip[0], ip[1], ip[2], ip[3], 0x01, (byte) 0xBB};
        out.write(req);
        out.flush();
        byte[] reply = new byte[10];
        int got = 0;
        while (got < 10) {
            int n = in.read(reply, got, 10 - got);
            if (n < 0) {
                return false;
            }
            got += n;
        }
        return reply[1] == 0x00;
    }

    private static Hit fakeTls(Proxy proxy, byte[] secret) {
        Hit hit = new Hit();
        Socket socket = null;
        long start = System.currentTimeMillis();
        try {
            String sni = new String(secret, 17, secret.length - 17, StandardCharsets.UTF_8).trim();
            if (sni.length() == 0 || sni.indexOf('.') < 0) {
                sni = "www.google.com";
            }
            byte[] key = new byte[16];
            System.arraycopy(secret, 1, key, 0, 16);
            int time = (int) (System.currentTimeMillis() / 1000L);
            byte[] stamp = new byte[] {
                    (byte) (time >>> 24), (byte) (time >>> 16), (byte) (time >>> 8), (byte) time
            };
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] digest = mac.doFinal(stamp);
            byte[] random = new byte[32];
            System.arraycopy(digest, 0, random, 0, 28);
            System.arraycopy(stamp, 0, random, 28, 4);
            byte[] hello = clientHello(random, sni);
            socket = new Socket();
            socket.connect(new InetSocketAddress(proxy.host, proxy.port), 5000);
            socket.setSoTimeout(4000);
            socket.getOutputStream().write(hello);
            socket.getOutputStream().flush();
            int b0 = socket.getInputStream().read();
            int b1 = socket.getInputStream().read();
            int b2 = socket.getInputStream().read();
            if (b0 == 0x16 && b1 == 0x03 && (b2 == 0x03 || b2 == 0x01)) {
                hit.code = "UP";
            } else if (b0 < 0) {
                hit.code = "HAND";
            } else {
                hit.code = "HAND";
            }
        } catch (Throwable ignored) {
            hit.code = hit.code.equals("UP") ? "UP" : "DOWN";
        } finally {
            hit.ms = (int) (System.currentTimeMillis() - start);
            if (socket != null) {
                try {
                    socket.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return hit;
    }

    private static byte[] clientHello(byte[] random, String sni) {
        byte[] name = sni.getBytes(StandardCharsets.UTF_8);
        byte[] sniExt = new byte[9 + name.length];
        sniExt[0] = 0x00;
        sniExt[1] = 0x00;
        int slen = 5 + name.length;
        sniExt[2] = (byte) (slen >>> 8);
        sniExt[3] = (byte) slen;
        sniExt[4] = (byte) ((name.length + 3) >>> 8);
        sniExt[5] = (byte) (name.length + 3);
        sniExt[6] = 0x00;
        sniExt[7] = (byte) (name.length >>> 8);
        sniExt[8] = (byte) name.length;
        System.arraycopy(name, 0, sniExt, 9, name.length);
        byte[] body = new byte[43 + 32 + 8 + sniExt.length];
        int p = 0;
        body[p++] = 0x03;
        body[p++] = 0x03;
        System.arraycopy(random, 0, body, p, 32);
        p += 32;
        body[p++] = 32;
        System.arraycopy(random, 0, body, p, 32);
        p += 32;
        body[p++] = 0x00;
        body[p++] = 0x02;
        body[p++] = (byte) 0xC0;
        body[p++] = 0x2F;
        body[p++] = 0x01;
        body[p++] = 0x00;
        body[p++] = (byte) (sniExt.length >>> 8);
        body[p++] = (byte) sniExt.length;
        System.arraycopy(sniExt, 0, body, p, sniExt.length);
        p += sniExt.length;
        byte[] handshake = new byte[4 + p];
        handshake[0] = 0x01;
        handshake[1] = (byte) (p >>> 16);
        handshake[2] = (byte) (p >>> 8);
        handshake[3] = (byte) p;
        System.arraycopy(body, 0, handshake, 4, p);
        byte[] rec = new byte[5 + handshake.length];
        rec[0] = 0x16;
        rec[1] = 0x03;
        rec[2] = 0x01;
        rec[3] = (byte) (handshake.length >>> 8);
        rec[4] = (byte) handshake.length;
        System.arraycopy(handshake, 0, rec, 5, handshake.length);
        return rec;
    }

    private static byte[] secretBytes(String raw) {
        String text = raw.trim();
        try {
            if (text.matches("(?i)[0-9a-f]+") && text.length() >= 32 && text.length() % 2 == 0) {
                return hex(text);
            }
            byte[] decoded = android.util.Base64.decode(text, android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP);
            if (decoded != null && decoded.length >= 16) {
                return decoded;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static byte[] hex(String text) {
        int n = text.length() / 2;
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) {
            out[i] = (byte) Integer.parseInt(text.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static boolean httpsOk(Context ctx, String url, Network net) {
        HttpURLConnection link = null;
        try {
            URL parsed = new URL(url);
            if (net != null) {
                try {
                    link = (HttpURLConnection) net.openConnection(parsed);
                } catch (Throwable ignored) {
                    link = null;
                }
            }
            if (link == null) {
                link = (HttpURLConnection) parsed.openConnection();
            }
            link.setConnectTimeout(6000);
            link.setReadTimeout(6000);
            link.setRequestMethod("GET");
            link.setInstanceFollowRedirects(false);
            link.setRequestProperty("Connection", "close");
            link.setRequestProperty("User-Agent", "Settings1Plus");
            int code = link.getResponseCode();
            return code >= 100 && code <= 599;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (link != null) {
                try {
                    link.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String fetch(String url, int timeout, int max) {
        HttpURLConnection link = null;
        try {
            link = (HttpURLConnection) new URL(url).openConnection();
            link.setConnectTimeout(timeout);
            link.setReadTimeout(timeout);
            link.setInstanceFollowRedirects(true);
            link.setRequestProperty("Connection", "close");
            int code = link.getResponseCode();
            if (code < 200 || code >= 400) {
                return "";
            }
            InputStream in = link.getInputStream();
            byte[] buf = new byte[4096];
            int total = 0;
            StringBuilder sb = new StringBuilder();
            int n;
            while (total < max && (n = in.read(buf)) >= 0) {
                sb.append(new String(buf, 0, n, StandardCharsets.UTF_8));
                total += n;
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return "";
        } finally {
            if (link != null) {
                try {
                    link.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static boolean vpnOn(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            Network[] nets = cm.getAllNetworks();
            if (nets == null) {
                return false;
            }
            for (int i = 0; i < nets.length; i++) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(nets[i]);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static Network findVpn(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return null;
            }
            Network active = cm.getActiveNetwork();
            Network[] nets = cm.getAllNetworks();
            Network fallback = null;
            if (nets == null) {
                return null;
            }
            for (int i = 0; i < nets.length; i++) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(nets[i]);
                if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    continue;
                }
                if (nets[i].equals(active)) {
                    return nets[i];
                }
                fallback = nets[i];
            }
            return fallback;
        } catch (Throwable t) {
            return null;
        }
    }
}
