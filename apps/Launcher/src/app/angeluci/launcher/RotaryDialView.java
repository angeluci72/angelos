package app.angeluci.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * Disco de marcar como el de los teléfonos antiguos, pero se marca tocando la cifra.
 *
 * Orden del disco original: 1 arriba a la derecha y, en sentido contrario a las agujas
 * del reloj, 2, 3... 9 y 0, que queda abajo a la derecha. El hueco entre el 0 y el 1 es
 * donde estaba el tope del dedo. En el centro va el botón verde de llamar.
 */
public class RotaryDialView extends View {

    public interface Listener {
        void onDigit(char digit);

        void onCall();
    }

    private static final String DIGITS = "1234567890";
    /** Ángulo del 1, en grados, medido como en matemáticas (0 = derecha, 90 = arriba). */
    private static final float FIRST_ANGLE = 60f;
    private static final float STEP_ANGLE = 30f;
    private static final int TARGET_NONE = -1;
    private static final int TARGET_CALL = DIGITS.length();

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] mHoleX = new float[DIGITS.length()];
    private final float[] mHoleY = new float[DIGITS.length()];

    private float mCx;
    private float mCy;
    private float mOuter;
    private float mHoleRadius;
    private float mCallRadius;
    private float mStopX0, mStopY0, mStopX1, mStopY1;

    private int mPressed = TARGET_NONE;
    private boolean mCallEnabled;
    private String mCallLabel = "";
    private Listener mListener;

    public RotaryDialView(Context context) {
        super(context);
        mText.setTextAlign(Paint.Align.CENTER);
        mText.setTypeface(Typeface.DEFAULT_BOLD);
        setFocusable(true);
    }

    public void setListener(Listener listener) {
        mListener = listener;
    }

    public void setCallLabel(String label) {
        mCallLabel = label;
        invalidate();
    }

    /** El botón de llamar sale gris mientras no haya ninguna cifra marcada. */
    public void setCallEnabled(boolean enabled) {
        if (mCallEnabled != enabled) {
            mCallEnabled = enabled;
            invalidate();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        mCx = w / 2f;
        mCy = h / 2f;
        mOuter = Math.min(w, h) / 2f;
        mHoleRadius = mOuter * 0.175f;
        float ring = mOuter - mHoleRadius - mOuter * 0.05f;
        mCallRadius = ring - mHoleRadius - mOuter * 0.06f;

        for (int i = 0; i < DIGITS.length(); i++) {
            double a = Math.toRadians(FIRST_ANGLE + STEP_ANGLE * i);
            mHoleX[i] = mCx + ring * (float) Math.cos(a);
            mHoleY[i] = mCy - ring * (float) Math.sin(a);
        }

        // Tope del dedo: en mitad del hueco entre el 0 y el 1.
        double stop = Math.toRadians(FIRST_ANGLE - STEP_ANGLE * 1.5f);
        mStopX0 = mCx + (ring - mHoleRadius * 0.6f) * (float) Math.cos(stop);
        mStopY0 = mCy - (ring - mHoleRadius * 0.6f) * (float) Math.sin(stop);
        mStopX1 = mCx + mOuter * (float) Math.cos(stop);
        mStopY1 = mCy - mOuter * (float) Math.sin(stop);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // Disco
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(0xFF212121);
        canvas.drawCircle(mCx, mCy, mOuter, mPaint);

        // Tope del dedo
        mPaint.setColor(0xFFBDBDBD);
        mPaint.setStrokeWidth(mHoleRadius * 0.35f);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(mStopX0, mStopY0, mStopX1, mStopY1, mPaint);

        // Cifras
        mText.setTextSize(mHoleRadius * 1.25f);
        mText.setColor(Color.BLACK);
        float digitBaseline = -(mText.ascent() + mText.descent()) / 2f;
        for (int i = 0; i < DIGITS.length(); i++) {
            mPaint.setColor(mPressed == i ? 0xFFFFD54F : Color.WHITE);
            canvas.drawCircle(mHoleX[i], mHoleY[i], mHoleRadius, mPaint);
            canvas.drawText(DIGITS, i, i + 1, mHoleX[i], mHoleY[i] + digitBaseline, mText);
        }

        // Botón de llamar, en el centro
        int green = mPressed == TARGET_CALL ? 0xFF1B5E20 : 0xFF2E7D32;
        mPaint.setColor(mCallEnabled ? green : 0xFF757575);
        canvas.drawCircle(mCx, mCy, mCallRadius, mPaint);
        mText.setColor(Color.WHITE);
        mText.setTextSize(mCallRadius * 0.42f);
        float labelBaseline = -(mText.ascent() + mText.descent()) / 2f;
        canvas.drawText(mCallLabel, mCx, mCy + labelBaseline, mText);
    }

    private int targetAt(float x, float y) {
        if (Math.hypot(x - mCx, y - mCy) <= mCallRadius) {
            return TARGET_CALL;
        }
        // Un poco más de margen que el círculo dibujado, para dedos poco precisos.
        float reach = mHoleRadius * 1.15f;
        for (int i = 0; i < DIGITS.length(); i++) {
            if (Math.hypot(x - mHoleX[i], y - mHoleY[i]) <= reach) {
                return i;
            }
        }
        return TARGET_NONE;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mPressed = targetAt(event.getX(), event.getY());
                if (mPressed != TARGET_NONE) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP: {
                // Cuenta la cifra donde se apoyó el dedo, aunque se mueva un poco al soltar.
                int target = mPressed;
                mPressed = TARGET_NONE;
                invalidate();
                if (mListener != null && target != TARGET_NONE) {
                    if (target == TARGET_CALL) {
                        mListener.onCall();
                    } else {
                        mListener.onDigit(DIGITS.charAt(target));
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                mPressed = TARGET_NONE;
                invalidate();
                return true;
            default:
                return true;
        }
    }
}
