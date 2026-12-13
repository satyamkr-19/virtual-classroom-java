package com.virtualclassroom.model.enums;

public enum AcademicYear {
    FE("First Year (FE)"),
    SE("Second Year (SE)"),
    TE("Third Year (TE)"),
    BE("Final Year (BE)");

    private final String displayName;

    AcademicYear(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
