package com.stonic.assistant;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityEvent;
import android.os.Bundle;
import android.graphics.Rect;
import java.util.List;

public class StonicAccessibilityService extends AccessibilityService {
    private static StonicAccessibilityService instance;

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;

        // Handle a saved WhatsApp draft only when WhatsApp is the active app.
        if (event.getPackageName() == null ||
            !"com.whatsapp".contentEquals(event.getPackageName())) return;
        String pending = getSharedPreferences("stonic_drafts", MODE_PRIVATE)
            .getString("pending_whatsapp_draft", null);
        if (pending == null || pending.isEmpty()) return;

        AccessibilityNodeInfo target = null;
        AccessibilityNodeInfo source = event.getSource();
        if (source != null && source.isEditable() && source.isEnabled()) target = source;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (target == null && root != null) target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (target == null && root != null) target = findFocusedEditable(root);
        if (target != null && target.isEditable() && target.isEnabled()) {
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, pending);
            if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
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


    // Returns text and visible control descriptions from the current app screen.
    public static String getActiveScreenText() {
        if (instance == null) return "Accessibility service is not connected.";
        AccessibilityNodeInfo root = instance.getRootInActiveWindow();
        if (root == null) return "No active screen is available.";
        StringBuilder out = new StringBuilder();
        appendNodeText(root, out, 0);
        String value = out.toString();
        return value.length() > 12000 ? value.substring(0, 12000) : value;
    }

    private static void appendNodeText(AccessibilityNodeInfo node, StringBuilder out, int depth) {
        if (node == null || depth > 35 || out.length() > 12000) return;
        CharSequence t = node.getText();
        CharSequence d = node.getContentDescription();
        boolean useful = (t != null && t.length() > 0) || (d != null && d.length() > 0)
            || node.isClickable() || node.isEditable() || node.isScrollable();
        if (useful) {
            Rect bounds = new Rect();
            node.getBoundsInScreen(bounds);
            out.append("[")
                .append(node.isClickable() ? "clickable " : "")
                .append(node.isEditable() ? "editable " : "")
                .append(node.isScrollable() ? "scrollable " : "")
                .append(bounds.flattenToString()).append("] ");
            if (t != null) out.append(t);
            if (d != null && (t == null || !d.toString().contentEquals(t))) out.append(" ").append(d);
            out.append("\\n");
        }
        for (int i = 0; i < node.getChildCount(); i++) appendNodeText(node.getChild(i), out, depth + 1);
    }

    public static boolean tapScreenPoint(float x, float y) {
        if (instance == null || android.os.Build.VERSION.SDK_INT < 24) return false;
        android.accessibilityservice.GestureDescription.Builder builder =
            new android.accessibilityservice.GestureDescription.Builder();
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(x, y);
        builder.addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 80));
        return instance.dispatchGesture(builder.build(), null, null);
    }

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
