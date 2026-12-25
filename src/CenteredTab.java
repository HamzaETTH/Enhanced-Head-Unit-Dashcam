package com.fvision.camera.export;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.TextView;
import android.graphics.drawable.Drawable;
import android.view.Gravity;

/** Center the icon and its label together, keeping the whole tab clickable. */
public final class CenteredTab extends TextView {
    public CenteredTab(Context context, AttributeSet attrs) {
        super(context, attrs);
        setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    }
    @Override protected void onSizeChanged(int w,int h,int oldWidth,int oldHeight) {
        super.onSizeChanged(w,h,oldWidth,oldHeight);
        Drawable top = getCompoundDrawables()[1];
        if (top != null) {
            int block = top.getBounds().height()+getCompoundDrawablePadding()+getLineHeight();
            setPadding(0,Math.max(0,(h-block)/2),0,0);
        }
    }
}
