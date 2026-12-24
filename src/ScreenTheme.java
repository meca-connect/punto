package mx.punto;

import android.graphics.*;

/** Display colors only. The stored ink masks, exports and recognition images stay unchanged. */
final class ScreenTheme {
    static final ScreenTheme LIGHT=new ScreenTheme(false),DARK=new ScreenTheme(true);
    final boolean dark;
    final int paper,ink,muted,shade,dialog,alert;
    final Paint display=new Paint();
    private ScreenTheme(boolean dark){
        this.dark=dark;
        paper=dark?Color.BLACK:Paper.WHITE;
        ink=dark?Color.WHITE:Paper.BLACK;
        muted=dark?0xffbbbbbb:0xff555555;
        shade=dark?0xff333333:0xffeeeeee;
        dialog=dark?android.R.style.Theme_Material_NoActionBar_Fullscreen:
                android.R.style.Theme_Material_Light_NoActionBar_Fullscreen;
        alert=dark?android.R.style.Theme_Material_Dialog_Alert:
                android.R.style.Theme_Material_Light_Dialog_Alert;
        if(dark)display.setColorFilter(new ColorMatrixColorFilter(new float[]{
            -1,0,0,0,255, 0,-1,0,0,255, 0,0,-1,0,255, 0,0,0,1,0
        }));
    }
}
