package tv.afnon.home;

import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.util.Collections;

/**
 * "My photos": a QR code that opens a page on the phone to send pictures to the TV. The page is served by the TV itself
 * ({@link PhotoServer}), on the home network only and only while this screen is in front.
 */
public class PhotosActivity extends Screen {
    private PhotoServer server;
    private ImageView qr;
    private TextView address, count, network;
    private String shown;

    @Override
    void build() {
        newRoot();
        TextView title = text(displayBold, 64, 0xFFFFFFFF);
        title.setText(t.photos());
        place(title, 160, 120, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView tip = text(ui400, 34, 0xFFFFFFFF);
        tip.setText(t.photosTip());
        tip.setLineSpacing(0, 1.3f);
        network = text(ui400, 28, 0xD9FFFFFF);
        address = text(ui500, 34, 0xFFFFFFFF);
        address.setTextDirection(View.TEXT_DIRECTION_LTR);
        count = text(ui400, 28, 0xFFFFFFFF);
        for (TextView v : new TextView[] {tip, address, network, count}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = v == tip ? 0 : Ui.ipx(36);
            words.addView(v, lp);
        }
        place(words, 160, 270, 860, ViewGroup.LayoutParams.WRAP_CONTENT);

        qr = new ImageView(this);
        GradientDrawable white = new GradientDrawable();
        white.setColor(0xFFFFFFFF);
        white.setCornerRadius(Ui.px(24));
        qr.setBackground(white);
        qr.setPadding(Ui.ipx(28), Ui.ipx(28), Ui.ipx(28), Ui.ipx(28));
        place(qr, 1190, 270, 560, 560);

        LinearLayout hints = new LinearLayout(this);
        place(hints, 160, 962, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        setHints(hints, Collections.singletonList(t.hintBackHome()));
        setContentView(root);
        shown = null;
        onTick();
    }

    @Override
    protected void onResume() {
        server = new PhotoServer(getApplicationContext(), t.lang);
        super.onResume();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onPause() {
        if (server != null) server.close();
        server = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.onPause();
    }

    @Override
    void onTick() {
        count.setText(t.photosCount(Photos.own(this).size()));
        String url = server == null ? null : server.address();
        network.setText(url == null ? t.photosNoNetwork() : t.photosWifi());
        String now = url == null ? "" : url;
        if (now.equals(shown)) return;
        shown = now;
        address.setText(now);
        qr.setVisibility(url == null ? View.INVISIBLE : View.VISIBLE);
        if (url != null) qr.setImageBitmap(code(url));
    }

    private static Bitmap code(String s) {
        try {
            int n = 504;
            BitMatrix m = new QRCodeWriter().encode(s, BarcodeFormat.QR_CODE, n, n, Collections.singletonMap(EncodeHintType.MARGIN, 0));
            int[] px = new int[n * n];
            for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) px[y * n + x] = m.get(x, y) ? 0xFF000000 : 0xFFFFFFFF;
            return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888);
        } catch (WriterException e) {
            return null;
        }
    }
}
