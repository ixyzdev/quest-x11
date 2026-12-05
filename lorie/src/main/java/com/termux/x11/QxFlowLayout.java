package com.termux.x11;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

public class QxFlowLayout extends ViewGroup {
    private final int spacing;

    public QxFlowLayout(Context context) {
        super(context);
        spacing = Math.round(12 * context.getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int left = 0;
        int top = 0;
        int rowHeight = 0;
        for (int index = 0; index < getChildCount(); index++) {
            View child = getChildAt(index);
            if (child.getVisibility() == GONE)
                continue;
            measureChild(child, widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            if (left > 0 && left + child.getMeasuredWidth() > width) {
                left = 0;
                top += rowHeight + spacing;
                rowHeight = 0;
            }
            left += child.getMeasuredWidth() + spacing;
            rowHeight = Math.max(rowHeight, child.getMeasuredHeight());
        }
        setMeasuredDimension(width, top + rowHeight);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l;
        int left = 0;
        int top = 0;
        int rowHeight = 0;
        for (int index = 0; index < getChildCount(); index++) {
            View child = getChildAt(index);
            if (child.getVisibility() == GONE)
                continue;
            if (left > 0 && left + child.getMeasuredWidth() > width) {
                left = 0;
                top += rowHeight + spacing;
                rowHeight = 0;
            }
            child.layout(left, top, left + child.getMeasuredWidth(), top + child.getMeasuredHeight());
            left += child.getMeasuredWidth() + spacing;
            rowHeight = Math.max(rowHeight, child.getMeasuredHeight());
        }
    }
}
