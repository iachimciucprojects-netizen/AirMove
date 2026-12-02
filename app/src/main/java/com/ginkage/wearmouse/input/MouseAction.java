package com.ginkage.wearmouse.input;

/** Actions a gesture can be mapped to (stored as int in settings). */
public final class MouseAction {
    public static final int NONE = 0;
    public static final int LEFT_CLICK = 1;
    public static final int DOUBLE_CLICK = 2;
    public static final int RIGHT_CLICK = 3;
    public static final int MIDDLE_CLICK = 4;
    public static final int NEXT_SLIDE = 5;
    public static final int PREV_SLIDE = 6;
    public static final int SPACE = 7;
    public static final int ENTER = 8;
    public static final int ESCAPE = 9;
    public static final int PAUSE = 10;
    /** First time: hold the left button down (drag); next time: release it. */
    public static final int DRAG = 11;

    /** Order shown in the settings lists. */
    public static final int[] ALL = {
        LEFT_CLICK, DRAG, DOUBLE_CLICK, RIGHT_CLICK, MIDDLE_CLICK,
        NEXT_SLIDE, PREV_SLIDE, SPACE, ENTER, ESCAPE, PAUSE, NONE
    };

    public static String label(int a) {
        switch (a) {
            case LEFT_CLICK: return "Клик";
            case DOUBLE_CLICK: return "Двойной клик";
            case RIGHT_CLICK: return "Правый клик";
            case MIDDLE_CLICK: return "Средний клик";
            case NEXT_SLIDE: return "Следующий слайд →";
            case PREV_SLIDE: return "Предыдущий слайд ←";
            case SPACE: return "Пробел";
            case ENTER: return "Enter";
            case ESCAPE: return "Esc";
            case PAUSE: return "Пауза курсора";
            case DRAG: return "Перетащить (зажать / отпустить)";
            default: return "Ничего";
        }
    }

    private MouseAction() {}
}
