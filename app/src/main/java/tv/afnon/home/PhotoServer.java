package tv.afnon.home;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.List;

/**
 * The page a phone opens to send pictures to the TV. It answers only on the home network, only under a random code that
 * changes each time and is shown on the TV, and only while {@link PhotosActivity} is open. It can add, show and remove
 * the user's own pictures and nothing else. The phone's browser shrinks each picture to the screen and makes it a JPEG,
 * so an iPhone's own format needs no work here.
 */
final class PhotoServer implements Closeable {
    private final Context c;
    private final String lang, code;
    private ServerSocket socket;

    PhotoServer(Context c, String lang) {
        this.c = c;
        this.lang = lang;
        code = String.valueOf(100000 + new SecureRandom().nextInt(900000));
        try {
            socket = open(8080);
        } catch (IOException busy) {
            try {
                socket = open(0);
            } catch (IOException e) {
                return;
            }
        }
        ServerSocket s = socket;
        new Thread(() -> {
            while (!s.isClosed()) {
                try {
                    Socket k = s.accept();
                    new Thread(() -> serve(k), "photo-page").start();
                } catch (IOException e) {
                    // Closed: the loop ends.
                }
            }
        }, "photo-server").start();
    }

    private static ServerSocket open(int port) throws IOException {
        ServerSocket s = new ServerSocket();
        s.setReuseAddress(true);
        s.bind(new InetSocketAddress(port));
        return s;
    }

    /** What the phone opens, or null without a home network. */
    String address() {
        String ip = ip();
        return socket == null || socket.isClosed() || ip == null ? null : "http://" + ip + ":" + socket.getLocalPort() + "/" + code;
    }

    private static String ip() {
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
                }
            }
        } catch (SocketException | NullPointerException ignored) {
            // No network.
        }
        return null;
    }

    @Override
    public void close() {
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {
            // Gone either way.
        }
    }

    private void serve(Socket k) {
        try (Socket s = k) {
            s.setSoTimeout(30_000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            if (!s.getInetAddress().isSiteLocalAddress() && !s.getInetAddress().isLoopbackAddress()) return;
            String[] first = line(in).split(" ");
            long length = -1;
            for (String h = line(in); !h.isEmpty(); h = line(in)) {
                if (h.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:")) {
                    try {
                        length = Long.parseLong(h.substring(15).trim());
                    } catch (NumberFormatException e) {
                        length = -1;
                    }
                }
            }
            if (first.length < 2 || !(first[1] + "/").startsWith("/" + code + "/")) {
                reply(out, 404, "text/plain", bytes("404"));
                return;
            }
            String what = first[1].substring(code.length() + 1);
            boolean post = "POST".equals(first[0]);
            if (!post && (what.isEmpty() || what.equals("/"))) {
                reply(out, 200, "text/html; charset=utf-8", bytes(page()));
            } else if (!post && what.startsWith("/p/")) {
                File f = find(what.substring(3));
                if (f == null) reply(out, 404, "text/plain", bytes("404"));
                else reply(out, 200, "image/jpeg", Photos.video(f.getName()) ? still(f) : read(f));
            } else if (post && what.equals("/video")) {
                if (length <= 0 || length > Photos.MAX_VIDEO || Photos.ownDir(c).getUsableSpace() - length < Photos.KEEP_FREE) reply(out, 413, "text/plain", bytes("size"));
                else if (Photos.own(c).size() >= Photos.MAX_OWN) reply(out, 409, "text/plain", bytes("full"));
                else {
                    boolean ok = Photos.save(Photos.ownDir(c), System.currentTimeMillis() + "_" + (System.nanoTime() % 100000) + ".mp4", in, length);
                    reply(out, ok ? 200 : 400, "text/plain", bytes(ok ? "ok" : "bad"));
                }
            } else if (post && what.equals("/add")) {
                if (length <= 0 || length > Photos.MAX_BYTES) reply(out, 413, "text/plain", bytes("size"));
                else if (Photos.own(c).size() >= Photos.MAX_OWN) reply(out, 409, "text/plain", bytes("full"));
                else {
                    boolean ok = Photos.save(Photos.ownDir(c), System.currentTimeMillis() + "_" + (System.nanoTime() % 100000) + ".jpg", in, length);
                    reply(out, ok ? 200 : 400, "text/plain", bytes(ok ? "ok" : "bad"));
                }
            } else if (post && what.startsWith("/del/")) {
                File f = find(what.substring(5));
                reply(out, f != null && f.delete() ? 200 : 404, "text/plain", bytes("ok"));
            } else reply(out, 404, "text/plain", bytes("404"));
        } catch (IOException | RuntimeException ignored) {
            // The phone went away.
        }
    }

    /** A video's first moments as a small picture, for the list on the phone; empty if it can't be read. */
    private static byte[] still(File f) {
        android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
        try {
            r.setDataSource(f.getPath());
            int sync = android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC;
            android.graphics.Bitmap b = android.os.Build.VERSION.SDK_INT >= 27 ? r.getScaledFrameAtTime(1_000_000, sync, 640, 640)
                : r.getFrameAtTime(1_000_000, sync);
            if (b == null) return new byte[0];
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out);
            return out.toByteArray();
        } catch (RuntimeException e) {
            return new byte[0];
        } finally {
            try {
                r.release();
            } catch (Exception ignored) {
                // Nothing held.
            }
        }
    }

    /** One of the user's pictures by its name: looked up in the list, so no other file can be named. */
    private File find(String name) {
        for (File f : Photos.own(c)) if (f.getName().equals(name)) return f;
        return null;
    }

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int ch;
        while ((ch = in.read()) >= 0 && ch != '\n') {
            if (ch != '\r') b.write(ch);
            if (b.size() > 8192) throw new IOException("line too long");
        }
        if (ch < 0 && b.size() == 0) throw new IOException("closed");
        return b.toString("UTF-8");
    }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static byte[] read(File f) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        }
        return b.toByteArray();
    }

    private static void reply(OutputStream out, int status, String type, byte[] body) throws IOException {
        out.write(bytes("HTTP/1.1 " + status + " \r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
            + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"));
        out.write(body);
        out.flush();
    }

    private String page() {
        boolean fr = "fr".equals(lang);
        String title = fr ? "Photos et vidéos de la télé" : "TV photos and videos", choose = fr ? "Choisir des photos ou des vidéos" : "Choose photos or videos",
            sending = fr ? "Envoi" : "Sending", sent = fr ? "C'est fait, regardez la télé." : "Done, look at the TV.",
            failed = fr ? "Envoi impossible. Gardez l'écran « Mes photos » ouvert sur la télé, puis réessayez."
                : "Couldn't send. Keep “My photos” open on the TV and try again.",
            big = fr ? "Cette vidéo est trop lourde. Choisissez-la en « Full HD », pas en 4K." : "This video is too large. Pick it in Full HD, not 4K.",
            full = fr ? "La télé a déjà " + Photos.MAX_OWN + " photos. Supprimez-en d'abord." : "The TV already has " + Photos.MAX_OWN + " photos. Delete some first.",
            remove = fr ? "Supprimer" : "Delete", sure = fr ? "Supprimer cette photo de la télé ?" : "Delete this photo from the TV?";
        StringBuilder list = new StringBuilder();
        List<File> own = Photos.own(c);
        Collections.reverse(own);
        for (File f : own) {
            list.append("<li><img loading=lazy alt='' src='/").append(code).append("/p/").append(f.getName()).append("'>").append(Photos.video(f.getName()) ? "<b>" + (fr ? "Vidéo" : "Video") + "</b>" : "").append("<button data-n='")
                .append(f.getName()).append("'>").append(remove).append("</button></li>");
        }
        return "<!DOCTYPE html><html lang=" + (fr ? "fr" : "en") + "><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
            + "<title>" + title + "</title><style>body{font:17px/1.4 -apple-system,sans-serif;margin:0 auto;padding:24px 16px;max-width:640px;background:#f5f6f7;color:#16202a}"
            + "h1{font-size:26px;margin:0 0 20px}label{display:block;background:#17506e;color:#fff;text-align:center;padding:18px;border-radius:12px;font-weight:600}"
            + "input{position:absolute;opacity:0;width:1px;height:1px}#m{min-height:24px;margin:16px 0}ul{list-style:none;padding:0;margin:0;display:grid;grid-template-columns:1fr 1fr;gap:12px}"
            + "img{width:100%;aspect-ratio:16/9;object-fit:cover;border-radius:8px;display:block}li{position:relative}li b{position:absolute;left:8px;top:8px;background:#16202a;color:#fff;font-size:13px;padding:2px 8px;border-radius:6px}li button{width:100%;min-height:44px;border:0;background:none;color:#a3261d;font:inherit}</style>"
            + "<h1>" + title + "</h1><label>" + choose + "<input id=f type=file accept='image/*,video/*' multiple></label><p id=m role=status></p><ul>" + list + "</ul>"
            + "<script>const B='/" + code + "',m=document.getElementById('m'),f=document.getElementById('f');"
            + "function jpg(file){return new Promise((ok,no)=>{const i=new Image,u=URL.createObjectURL(file);i.onerror=no;i.onload=()=>{"
            + "const k=Math.min(1,Math.max(1920/i.naturalWidth,1080/i.naturalHeight)),c=document.createElement('canvas');"
            + "c.width=Math.round(i.naturalWidth*k);c.height=Math.round(i.naturalHeight*k);c.getContext('2d').drawImage(i,0,0,c.width,c.height);"
            + "URL.revokeObjectURL(u);c.toBlob(b=>b?ok(b):no(),'image/jpeg',.88)};i.src=u})}"
            + "function up(x,say){return new Promise((ok,no)=>{const q=new XMLHttpRequest;q.open('POST',B+'/video');q.upload.onprogress=e=>say(Math.round(e.loaded/e.total*100));"
            + "q.onload=()=>ok({status:q.status,ok:q.status==200});q.onerror=no;q.send(x)})}"
            + "f.onchange=async()=>{const a=[...f.files];let n=0;for(const x of a){m.textContent=\"" + sending + " \"+(++n)+' / '+a.length;"
            + "try{const v=x.type.startsWith('video/')||/\\.(mp4|mov|m4v)$/i.test(x.name);const r=v?await up(x,p=>m.textContent=\"" + sending + " \"+n+' / '+a.length+' · '+p+' %'):await fetch(B+'/add',{method:'POST',body:await jpg(x)});"
            + "if(r.status==413){m.textContent=\"" + big + "\";return}if(r.status==409){m.textContent=\"" + full + "\";return}if(!r.ok)throw 0}"
            + "catch(e){m.textContent=\"" + failed + "\";return}}if(n){m.textContent=\"" + sent + "\";setTimeout(()=>location.reload(),1200)}};"
            + "document.querySelectorAll('li button').forEach(b=>b.onclick=async()=>{if(!confirm(\"" + sure + "\"))return;"
            + "try{await fetch(B+'/del/'+b.dataset.n,{method:'POST'})}catch(e){}location.reload()})</script></html>";
    }
}
