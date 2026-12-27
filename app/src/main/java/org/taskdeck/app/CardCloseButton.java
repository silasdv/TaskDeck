package org.taskdeck.app;
import android.graphics.*;
import android.graphics.drawable.Drawable;
/** Touch close button: a tab filling a task card's top-right corner (card foreground), sized close to the tappable corner so what is drawn is what closes. */
final class CardCloseButton extends Drawable {
    final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG),cross=new Paint(Paint.ANTI_ALIAS_FLAG);final float density,size;
    CardCloseButton(int text,int surface,float density,boolean small){fill.setColor(surface);cross.setColor(text);cross.setStyle(Paint.Style.STROKE);cross.setStrokeCap(Paint.Cap.ROUND);cross.setStrokeWidth(1.8f*density);this.density=density;size=width(small)*density;}
    /** Drawn tab size in dp; the chip row keeps clear of it. */
    static int width(boolean small){return small?24:30;}
    /** Side of the square top-right corner that closes the app: up to target, but never more than half the card. */
    static int corner(int width,int height,int target){return Math.max(1,Math.min(target,Math.min(width,height)/2));}
    static boolean hit(int width,int height,float x,float y,int target){int side=corner(width,height,target);return x>=width-side&&x<=width&&y>=0&&y<=side;}
    @Override public void draw(Canvas canvas){
        // Inside the card's 2dp focus border, following its 12dp corner; the inner corner is rounded.
        Rect b=getBounds();float edge=2*density,s=Math.min(size,Math.min(b.width(),b.height())/2f),right=b.right-edge,top=b.top+edge,outer=10*density,inner=Math.min(12*density,s/2);
        Path tab=new Path();tab.addRoundRect(new RectF(right-s,top,right,top+s),new float[]{0,0,outer,outer,0,0,inner,inner},Path.Direction.CW);canvas.drawPath(tab,fill);
        float cx=right-s/2+density,cy=top+s/2-density,arm=Math.max(3*density,s*.14f);canvas.drawLine(cx-arm,cy-arm,cx+arm,cy+arm,cross);canvas.drawLine(cx+arm,cy-arm,cx-arm,cy+arm,cross);
    }
    @Override public void setAlpha(int alpha){fill.setAlpha(alpha);cross.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter filter){fill.setColorFilter(filter);cross.setColorFilter(filter);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
