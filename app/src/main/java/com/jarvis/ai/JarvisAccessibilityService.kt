package com.jarvis.ai

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

class JarvisAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (activeService === this) activeService = null
        super.onDestroy()
    }

    private fun clickVisibleText(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val wanted = target.trim().lowercase(Locale.ROOT)
        if (wanted.isBlank()) return false
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            val label = listOfNotNull(
                node.text?.toString(),
                node.contentDescription?.toString()
            ).joinToString(" ").lowercase(Locale.ROOT)
            if (label.contains(wanted)) {
                var clickable: AccessibilityNodeInfo? = node
                while (clickable != null) {
                    if (clickable.isClickable && clickable.isEnabled) {
                        return clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    }
                    clickable = clickable.parent
                }
            }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(stack::add)
            }
        }
        return false
    }

    private fun swipe(direction: String): Boolean {
        val width = resources.displayMetrics.widthPixels.toFloat()
        val height = resources.displayMetrics.heightPixels.toFloat()
        val centerX = width / 2f
        val centerY = height / 2f
        val path = Path()
        when (direction) {
            "up" -> {
                path.moveTo(centerX, height * 0.78f)
                path.lineTo(centerX, height * 0.25f)
            }
            "down" -> {
                path.moveTo(centerX, height * 0.25f)
                path.lineTo(centerX, height * 0.78f)
            }
            "left" -> {
                path.moveTo(width * 0.82f, centerY)
                path.lineTo(width * 0.18f, centerY)
            }
            "right" -> {
                path.moveTo(width * 0.18f, centerY)
                path.lineTo(width * 0.82f, centerY)
            }
            else -> return false
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 280))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun longClickVisibleText(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val wanted = target.trim().lowercase(Locale.ROOT)
        if (wanted.isBlank()) return false
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            val label = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
                .joinToString(" ").lowercase(Locale.ROOT)
            if (label.contains(wanted)) {
                var candidate: AccessibilityNodeInfo? = node
                while (candidate != null) {
                    if (candidate.isEnabled && candidate.isLongClickable) {
                        return candidate.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
                    }
                    candidate = candidate.parent
                }
            }
            for (index in 0 until node.childCount) node.getChild(index)?.let(stack::add)
        }
        return false
    }

    private fun scroll(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            if (node.isScrollable && node.isEnabled) {
                val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                if (node.performAction(action)) return true
            }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(stack::add)
            }
        }
        return false
    }

    private fun execute(command: String): String? {
        val value = command.trim().lowercase(Locale.ROOT)
        return when {
            value == "назад" || value == "вернись назад" -> {
                if (performGlobalAction(GLOBAL_ACTION_BACK)) "Возвращаюсь назад."
                else "Не удалось выполнить команду «Назад»."
            }
            value == "домой" || value == "на главный экран" || value == "рабочий стол" -> {
                if (performGlobalAction(GLOBAL_ACTION_HOME)) "Открываю главный экран."
                else "Не удалось открыть главный экран."
            }
            value.contains("открой уведомления") || value == "покажи уведомления" -> {
                if (performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)) "Открываю панель уведомлений."
                else "Не удалось открыть уведомления."
            }
            value.contains("открой быстрые настройки") || value == "покажи шторку" -> {
                if (performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)) "Открываю быстрые настройки."
                else "Не удалось открыть быстрые настройки."
            }
            value == "свайп вверх" || value == "проведи вверх" ->
                if (swipe("up")) "Выполняю свайп вверх." else "Не удалось выполнить свайп."
            value == "свайп вниз" || value == "проведи вниз" ->
                if (swipe("down")) "Выполняю свайп вниз." else "Не удалось выполнить свайп."
            value == "свайп влево" || value == "проведи влево" ->
                if (swipe("left")) "Выполняю свайп влево." else "Не удалось выполнить свайп."
            value == "свайп вправо" || value == "проведи вправо" ->
                if (swipe("right")) "Выполняю свайп вправо." else "Не удалось выполнить свайп."
            value.startsWith("удерживай ") || value.startsWith("долгое нажатие ") -> {
                val target = value.replaceFirst(Regex("^(удерживай|долгое нажатие)\\s*"), "").trim()
                if (longClickVisibleText(target)) "Удерживаю «$target»."
                else "Не нашёл элемент «$target» для долгого нажатия."
            }
            value.contains("прокрути вниз") || value == "листай вниз" || value == "вниз" -> {
                if (scroll(true)) "Прокручиваю вниз."
                else "На этом экране нет доступного элемента для прокрутки."
            }
            value.contains("прокрути вверх") || value == "листай вверх" || value == "вверх" -> {
                if (scroll(false)) "Прокручиваю вверх."
                else "На этом экране нет доступного элемента для прокрутки."
            }
            value.startsWith("нажми ") || value.startsWith("нажми на ") ||
                value.startsWith("выбери ") || value.startsWith("коснись ") -> {
                val target = value.replaceFirst(Regex("^(нажми\\s+на|нажми|выбери|коснись)\\s*"), "").trim()
                if (clickVisibleText(target)) "Нажимаю «$target»."
                else "Не нашёл на текущем экране доступную кнопку или надпись «$target»."
            }
            else -> null
        }
    }

    companion object {
        @Volatile private var activeService: JarvisAccessibilityService? = null

        fun dispatch(command: String): String? {
            val value = command.trim().lowercase(Locale.ROOT)
            val isScreenCommand = value == "назад" || value == "вернись назад" ||
                value == "домой" || value == "на главный экран" || value == "рабочий стол" ||
                value.contains("открой уведомления") || value == "покажи уведомления" ||
                value.contains("открой быстрые настройки") || value == "покажи шторку" ||
                value == "свайп вверх" || value == "проведи вверх" ||
                value == "свайп вниз" || value == "проведи вниз" ||
                value == "свайп влево" || value == "проведи влево" ||
                value == "свайп вправо" || value == "проведи вправо" ||
                value.startsWith("удерживай ") || value.startsWith("долгое нажатие ") ||
                value.contains("прокрути вниз") || value == "листай вниз" || value == "вниз" ||
                value.contains("прокрути вверх") || value == "листай вверх" || value == "вверх" ||
                value.startsWith("нажми ") || value.startsWith("нажми на ") ||
                value.startsWith("выбери ") || value.startsWith("коснись ")
            if (!isScreenCommand) return null
            val service = activeService
            return service?.execute(command)
                ?: "Управление экраном ещё не включено. Открой настройки JARVIS и активируй службу специальных возможностей."
        }
    }
}
