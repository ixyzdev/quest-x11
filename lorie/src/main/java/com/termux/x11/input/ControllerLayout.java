package com.termux.x11.input;

public final class ControllerLayout {
    public static final String BACK = "key:KEYCODE_BACK";
    public static final String STICK = "scroll";
    public static final String TOUCH = "touch";
    public static final String NOTHING = "nothing";
    public static final String[] INPUTS = { BACK, "scroll:up", "scroll:down", "scroll:left", "scroll:right" };
    public static final String XR = "xr:";
    public static final String[] XR_INPUTS = {
            XR + "Y", XR + "X", XR + "Left stick up", XR + "Left stick down", XR + "Left stick left",
            XR + "Left stick right", XR + "Left stick press",
            XR + "B", XR + "A", XR + "Right stick up", XR + "Right stick down", XR + "Right stick left",
            XR + "Right stick right", XR + "Right stick press",
    };

    private ControllerLayout() {}

    public static String input(String button) {
        if (button.endsWith(" press"))
            return NOTHING;
        if (button.contains(" joystick "))
            return STICK + ":" + button.substring(button.lastIndexOf(' ') + 1);
        switch (button) {
            case "Left stick": case "Right stick": return STICK;
            case "B": case "Y": return BACK;
            case "A": case "X": case "Right trigger": case "Left trigger": return TOUCH;
            default: return NOTHING;
        }
    }

    public static String xrInput(String button) {
        switch (button) {
            case "A": case "B": case "X": case "Y": case "Left stick": case "Right stick": return XR + button;
            default: return NOTHING;
        }
    }

    public static boolean isStickGroup(String input) {
        return input.equals(STICK) || input.startsWith(XR) && input.endsWith(" stick");
    }

    public static boolean repeats(String input) {
        return input.startsWith(XR) && input.contains(" stick ") && !input.endsWith(" press");
    }

    public static String defaultAction(String input) {
        if (input.equals(XR + "A"))
            return "click:right";
        return repeats(input) && input.startsWith(XR + "Right") ? STICK + ":" + input.substring(input.lastIndexOf(' ') + 1) : null;
    }

    public static boolean isGrip(String input) {
        return input.startsWith(XR) && input.endsWith(" grip");
    }

    public static boolean isLeft(String input) {
        return input.equals(XR + "X") || input.equals(XR + "Y") || input.startsWith(XR + "Left");
    }

    public static boolean isStick(String input) {
        return input.equals(STICK) || input.startsWith(STICK + ":");
    }

    public static boolean isMappable(String input) {
        return input.equals(BACK) || isStick(input) || input.startsWith(XR);
    }

    public static boolean sends(String buttonInput, String selection) {
        if (selection == null)
            return false;
        if (buttonInput.startsWith(XR))
            return selection.startsWith(buttonInput) || buttonInput.startsWith(selection);
        if (buttonInput.equals(STICK) || selection.equals(STICK))
            return isStick(buttonInput) && isStick(selection);
        return buttonInput.equals(selection);
    }

    public static int index(String input) {
        for (int i = 0; i < INPUTS.length; i++)
            if (INPUTS[i].equals(input))
                return i;
        return -1;
    }
}
