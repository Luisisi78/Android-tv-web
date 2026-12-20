package com.rusttv.browser;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.WebView;

public final class CursorOverlayView extends View {
    private final Paint outerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());

    private WebView targetWebView;
    private Runnable onReachTop;

    private float cursorX = 0f;
    private float cursorY = 0f;
    private boolean initialized = false;
    private boolean visible = true;

    private boolean upHeld = false;
    private boolean downHeld = false;
    private boolean leftHeld = false;
    private boolean rightHeld = false;
    private int holdTicks = 0;

    private final Runnable moveTick = new Runnable() {
        @Override
        public void run() {
            if (!upHeld && !downHeld && !leftHeld && !rightHeld) {
                holdTicks = 0;
                return;
            }
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }

            holdTicks++;
            float speed = Math.min(28f, 5.5f + holdTicks * 0.85f);
            int scrollStep = Math.round(speed * 1.9f);
            float edge = Math.max(36f, h * 0.08f);

            if (leftHeld) cursorX -= speed;
            if (rightHeld) cursorX += speed;
            if (upHeld) {
                if (cursorY <= edge && targetWebView != null && targetWebView.canScrollVertically(-1)) {
                    targetWebView.scrollBy(0, -scrollStep);
                    cursorY = Math.max(4f, cursorY - speed * 0.35f);
                } else {
                    cursorY -= speed;
                    if (cursorY <= 2f && onReachTop != null) {
                        stopAll();
                        cursorY = 6f;
                        onReachTop.run();
                        return;
                    }
                }
            }
            if (downHeld) {
                if (cursorY >= h - edge && targetWebView != null && targetWebView.canScrollVertically(1)) {
                    targetWebView.scrollBy(0, scrollStep);
                    cursorY = Math.min(h - 4f, cursorY + speed * 0.35f);
                } else {
                    cursorY += speed;
                }
            }

            cursorX = Math.max(4f, Math.min(w - 5f, cursorX));
            cursorY = Math.max(4f, Math.min(h - 5f, cursorY));

            showCursor();
            invalidate();
            handler.postDelayed(this, 16);
        }
    };

    private final Runnable hideTask = new Runnable() {
        @Override
        public void run() {
            visible = false;
            invalidate();
        }
    };

    public CursorOverlayView(Context context) {
        super(context);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);

        outerPaint.setStyle(Paint.Style.STROKE);
        outerPaint.setStrokeWidth(4f);
        outerPaint.setColor(Color.WHITE);

        innerPaint.setStyle(Paint.Style.STROKE);
        innerPaint.setStrokeWidth(2f);
        innerPaint.setColor(0xFFEA580C);

        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0xFFEA580C);
    }

    public void attach(WebView webView, Runnable onReachTop) {
        this.targetWebView = webView;
        this.onReachTop = onReachTop;
    }

    public boolean handleDpadKey(KeyEvent event) {
        int code = event.getKeyCode();
        int action = event.getAction();
        boolean isDown = (action == KeyEvent.ACTION_DOWN);

        if (!isDown && action != KeyEvent.ACTION_UP) {
            return false;
        }

        boolean wasIdle = !(upHeld || downHeld || leftHeld || rightHeld);
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
                upHeld = isDown;
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                downHeld = isDown;
                break;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                leftHeld = isDown;
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                rightHeld = isDown;
                break;
            default:
                return false;
        }

        if (isDown) {
            showCursor();
            if (wasIdle) {
                handler.removeCallbacks(moveTick);
                handler.post(moveTick);
            }
        } else if (!(upHeld || downHeld || leftHeld || rightHeld)) {
            handler.removeCallbacks(moveTick);
            holdTicks = 0;
        }
        return true;
    }

    public void clickAtCursor() {
        if (!visible) {
            showCursor();
            return;
        }
        if (targetWebView == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, cursorX, cursorY, 0);
        MotionEvent up = MotionEvent.obtain(now, now + 45, MotionEvent.ACTION_UP, cursorX, cursorY, 0);
        targetWebView.dispatchTouchEvent(down);
        targetWebView.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
        scheduleHide();
    }

    public void showCursor() {
        visible = true;
        invalidate();
        scheduleHide();
    }

    public void hideCursor() {
        stopAll();
        visible = false;
        invalidate();
    }

    public void stopAll() {
        upHeld = false;
        downHeld = false;
        leftHeld = false;
        rightHeld = false;
        holdTicks = 0;
        handler.removeCallbacks(moveTick);
        handler.removeCallbacks(hideTask);
    }

    private void scheduleHide() {
        handler.removeCallbacks(hideTask);
        handler.postDelayed(hideTask, 5000);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (!initialized && w > 0 && h > 0) {
            cursorX = w / 2f;
            cursorY = h / 2f;
            initialized = true;
        } else if (w > 0 && h > 0) {
            cursorX = Math.max(4f, Math.min(w - 5f, cursorX));
            cursorY = Math.max(4f, Math.min(h - 5f, cursorY));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!visible) {
            return;
        }
        canvas.drawCircle(cursorX, cursorY, 13f, outerPaint);
        canvas.drawCircle(cursorX, cursorY, 11f, innerPaint);
        canvas.drawCircle(cursorX, cursorY, 3.5f, dotPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAll();
        super.onDetachedFromWindow();
    }
}

