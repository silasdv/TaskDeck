package org.taskdeck.app;
import android.graphics.*;
import android.graphics.drawable.Drawable;
/** Screen position symbol beside an app's name: two stacked screens (a wider top, a 4:3 bottom); the ones the app is on are filled. */
final class ScreenGlyph extends Drawable {
    static final int TOP=1,BOTTOM=2;
    final Paint on=new Paint(Paint.ANTI_ALIAS_FLAG),off=new Paint(Paint.ANTI_ALIAS_FLAG);final int screens;final float density;
    /** screens: TOP and/or BOTTOM bits, from ScreenSections.position. */
    ScreenGlyph(int screens,int accent,int muted,float density){this.screens=screens;this.density=density;on.setColor(accent);off.setColor(muted);off.setStyle(Paint.Style.STROKE);off.setStrokeWidth(1.2f*density);setBounds(0,0,Math.round(14*density),Math.round(16*density));}
    @Override public void draw(Canvas canvas){
        Rect b=getBounds();float d=density,r=1.5f*d,inset=.6f*d;
        RectF top=new RectF(b.left+inset,b.top+inset,b.right-inset,b.top+7*d),bottom=new RectF(b.left+2*d,b.top+9*d,b.right-2*d,b.bottom-inset);
        canvas.drawRoundRect(top,r,r,(screens&TOP)!=0?on:off);canvas.drawRoundRect(bottom,r,r,(screens&BOTTOM)!=0?on:off);
    }
    @Override public int getIntrinsicWidth(){return Math.round(14*density);}
    @Override public int getIntrinsicHeight(){return Math.round(16*density);}
    @Override public void setAlpha(int alpha){on.setAlpha(alpha);off.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter filter){on.setColorFilter(filter);off.setColorFilter(filter);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
