package com.daon.sdk.face.application;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import com.daon.sdk.face.CameraTools;

/**
 * Simple face tracker view
 */
public class TrackerView extends SurfaceView {

    private final Paint paint;

    private float imageWidth = 640.0f;
    private float imageHeight = 480.0f;

    private int x;
    private int y;
    private int width;
    private int height;

    private final SurfaceHolder holder;


    public TrackerView(Context context, AttributeSet attrs) {
        super(context, attrs);

        setZOrderOnTop(true);

        holder = getHolder();
        holder.setFormat(PixelFormat.TRANSPARENT);

        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.LTGRAY);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(8.0f);
    }

    public TrackerView(Context context) {
        this(context, null);
    }

    public void setArea(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public void setPosition(Rect face) {

        if (!holder.getSurface().isValid())
            return;

        final Canvas canvas = holder.lockCanvas();

        if (canvas == null)
            return;

        try {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
            if (!face.isEmpty()) {
                float viewWidth = width > 0 ? width : canvas.getWidth();
                float viewHeight = height > 0 ? height : canvas.getHeight();
                RectF rect = project(face, imageWidth, imageHeight, viewWidth, viewHeight);
                rect.offset(x, y);
                canvas.drawRect(rect, paint);
            }
        } finally {
            holder.unlockCanvasAndPost(canvas);
        }
    }

    public void setImageSize(float width, float height) {
        setImageSize(width, height, CameraTools.getImageOrientation(getContext()));
    }

    public void setImageSize(float width, float height, int imageOrientation) {
        boolean swap = imageOrientation == 90 || imageOrientation == 270;
        imageWidth = swap ? height : width;
        imageHeight = swap ? width : height;
    }

    static RectF project(Rect face, float imageWidth, float imageHeight,
                         float viewWidth, float viewHeight) {
        float xScale = viewWidth / imageWidth;
        float yScale = viewHeight / imageHeight;
        return new RectF(viewWidth - face.right * xScale, face.top * yScale,
                viewWidth - face.left * xScale, face.bottom * yScale);
    }

}
