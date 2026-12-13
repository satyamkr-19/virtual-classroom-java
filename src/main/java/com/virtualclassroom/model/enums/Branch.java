package com.virtualclassroom.model.enums;

public enum Branch {
    IT("Information Technology"),
    COMP("Computer Engineering"),
    MECH("Mechanical Engineering"),
    ENTC("Electronics & Telecommunication");

    private final String displayName;

    Branch(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
