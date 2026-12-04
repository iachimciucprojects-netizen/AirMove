package com.ginkage.wearmouse.input

/** Actions a gesture can be mapped to (stored as int in settings). */
object MouseAction {
    const val NONE = 0
    const val LEFT_CLICK = 1
    const val DOUBLE_CLICK = 2
    const val RIGHT_CLICK = 3
    const val MIDDLE_CLICK = 4
    const val NEXT_SLIDE = 5
    const val PREV_SLIDE = 6
    const val SPACE = 7
    const val ENTER = 8
    const val ESCAPE = 9
    const val PAUSE = 10
    /** First time: hold the left button down (drag); next time: release it. */
    const val DRAG = 11

    /** Order shown in the settings lists. */
    @JvmField
    val ALL = intArrayOf(
        LEFT_CLICK, DRAG, DOUBLE_CLICK, RIGHT_CLICK, MIDDLE_CLICK,
        NEXT_SLIDE, PREV_SLIDE, SPACE, ENTER, ESCAPE, PAUSE, NONE,
    )

    @JvmStatic
    fun label(a: Int): String = when (a) {
        LEFT_CLICK -> "Клик"
        DOUBLE_CLICK -> "Двойной клик"
        RIGHT_CLICK -> "Правый клик"
        MIDDLE_CLICK -> "Средний клик"
        NEXT_SLIDE -> "Следующий слайд →"
        PREV_SLIDE -> "Предыдущий слайд ←"
        SPACE -> "Пробел"
        ENTER -> "Enter"
        ESCAPE -> "Esc"
        PAUSE -> "Пауза курсора"
        DRAG -> "Перетащить (зажать / отпустить)"
        else -> "Ничего"
    }
}
