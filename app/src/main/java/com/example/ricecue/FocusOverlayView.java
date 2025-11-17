package com.example.ricecue;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;
import android.graphics.PorterDuff;

public class FocusOverlayView extends View {

    private final Paint dimPaint = new Paint();
    private final Paint clearPaint = new Paint();
    private final RectF boxRect = new RectF();

    public FocusOverlayView(Context context) { super(context); init(); }
    public FocusOverlayView(Context context, AttributeSet attrs) { super(context, attrs); init(); }
    public FocusOverlayView(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); init(); }

    private void init() {
        dimPaint.setColor(0x99000000); // semi-transparent black
        clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        
        // Convert dp to pixels (assuming 160 dpi as standard)
        float density = getResources().getDisplayMetrics().density;
        int marginDp = 16; // Further reduced margin to make corner markers wider and better match captured image
        int heightDp = 180; // Slightly reduced height for better aspect ratio
        
        int marginPx = (int) (marginDp * density);
        int heightPx = (int) (heightDp * density);
        
        int left = marginPx;
        int right = w - marginPx;
        int top = h / 2 - heightPx / 2;
        int bottom = top + heightPx;
        
        boxRect.set(left, top, right, bottom);
        
        Log.d("FocusOverlayView", "Overlay dimensions: " + left + ", " + top + ", " + right + ", " + bottom);
        Log.d("FocusOverlayView", "Screen dimensions: " + w + "x" + h);
        Log.d("FocusOverlayView", "Overlay size: " + (right - left) + "x" + (bottom - top));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawRect(0, 0, getWidth(), getHeight(), dimPaint);

        // cut out the center rectangle (with corner markers look)
        float density = getResources().getDisplayMetrics().density;
        float cornerRadius = 8f * density; // matches uploadCardView cardCornerRadius
        canvas.drawRoundRect(boxRect, cornerRadius, cornerRadius, clearPaint);
        Paint stroke = new Paint();
        stroke.setColor(0xFFFFFFFF);
        stroke.setStrokeWidth(8f); // Increased stroke width for better visibility
        stroke.setStyle(Paint.Style.STROKE);

        float corner = 60f; // Increased corner marker size for better visibility
        // top-left
        canvas.drawLine(boxRect.left, boxRect.top, boxRect.left + corner, boxRect.top, stroke);
        canvas.drawLine(boxRect.left, boxRect.top, boxRect.left, boxRect.top + corner, stroke);
        // top-right
        canvas.drawLine(boxRect.right - corner, boxRect.top, boxRect.right, boxRect.top, stroke);
        canvas.drawLine(boxRect.right, boxRect.top, boxRect.right, boxRect.top + corner, stroke);
        // bottom-left
        canvas.drawLine(boxRect.left, boxRect.bottom, boxRect.left + corner, boxRect.bottom, stroke);
        canvas.drawLine(boxRect.left, boxRect.bottom - corner, boxRect.left, boxRect.bottom, stroke);
        // bottom-right
        canvas.drawLine(boxRect.right - corner, boxRect.bottom, boxRect.right, boxRect.bottom, stroke);
        canvas.drawLine(boxRect.right, boxRect.bottom - corner, boxRect.right, boxRect.bottom, stroke);
    }

    // Getter method to expose the overlay rectangle coordinates
    public RectF getOverlayRect() {
        return new RectF(boxRect);
    }
}




