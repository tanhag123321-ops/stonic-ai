package com.stonic.assistant;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityEvent;
import android.os.Bundle;
import java.util.List;

public class StonicAccessibilityService extends AccessibilityService {
    private static StonicAccessibilityService instance;

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null ||
            !"com.whatsapp".contentEquals(event.getPackageName())) return;

        String pending = getSharedPreferences("stonic_drafts", MODE_PRIVATE)
            .getString("pending_whatsapp_draft", null);
        if (pending == null || pending.isEmpty()) return;

        AccessibilityNodeInfo target = null;
        AccessibilityNodeInfo source = event.getSource();

        // Prefer the exact WhatsApp field the user just tapped or focused.
        if (source != null && source.isEditable() && source.isEnabled()) {
            target = source;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (target == null && root != null) {
            target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        }
        if (target == null && root != null) {
            target = findFocusedEditable(root);
        }

        if (target != null && target.isEditable() && target.isEnabled()) {
            Bundle args = new Bundle();
            args.putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, pending);
            boolean success = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            if (success) {
                getSharedPreferences("stonic_drafts", MODE_PRIVATE).edit()
                    .remove("pending_whatsapp_draft").apply();
            }
        }
    }

    @Override public void onInterrupt() { }
    @Override public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    public static boolean isEnabled() { return instance != null; }

    public static boolean typeIntoFocusedField(String text) {
        if (instance == null || text == null) return false;
        AccessibilityNodeInfo root = instance.getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (target == null || !target.isEditable()) target = findEditableNode(root);
        if (target == null || !target.isEditable()) return false;
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    private static AccessibilityNodeInfo findFocusedEditable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable() && node.isEnabled() && node.isFocused()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findFocusedEditable(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }

    private static AccessibilityNodeInfo findEditableNode(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable() && node.isEnabled()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findEditableNode(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }

    public static boolean goBack() {
        return instance != null && instance.performGlobalAction(GLOBAL_ACTION_BACK);
    }

    public static boolean goHome() {
        return instance != null && instance.performGlobalAction(GLOBAL_ACTION_HOME);
    }

    public static boolean scroll(boolean down) {
        if (instance == null) return false;
        AccessibilityNodeInfo root = instance.getRootInActiveWindow();
        if (root == null) return false;
        return scrollNode(root, down);
    }

    private static boolean scrollNode(AccessibilityNodeInfo node, boolean down) {
        if (node == null) return false;
        int action = down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD :
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
        if (node.isScrollable() && node.performAction(action)) return true;
        for (int i = 0; i < node.getChildCount(); i++) {
            if (scrollNode(node.getChild(i), down)) return true;
        }
        return false;
    }

    public static boolean clickVisibleText(String text) {
        if (instance == null || text == null || text.trim().isEmpty()) return false;
        AccessibilityNodeInfo root = instance.getRootInActiveWindow();
        if (root == null) return false;
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(text);
        if (nodes == null) return false;
        for (AccessibilityNodeInfo node : nodes) {
            AccessibilityNodeInfo current = node;
            while (current != null) {
                if (current.isClickable() &&
                    current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                current = current.getParent();
            }
        }
        return false;
    }
}
