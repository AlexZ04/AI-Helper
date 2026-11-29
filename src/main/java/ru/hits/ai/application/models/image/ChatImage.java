package ru.hits.ai.application.models.image;

public record ChatImage(String dataUrl, int width, int height) {
    @Override
    public String toString() {
        return "ChatImage[" + width + "x" + height + "]";
    }
}
