package com.virtualclassroom.model.enums;

public enum MaterialType {
    PPT("Presentation (PPT/PPTX)"),
    PDF("PDF Document"),
    VIDEO("Video Lecture"),
    DOCUMENT("Study Notes / Document");

    private final String displayName;

    MaterialType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
