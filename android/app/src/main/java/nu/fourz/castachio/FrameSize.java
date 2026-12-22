package nu.fourz.castachio;

record FrameSize(int width, int height) {
    FrameSize fit(int availableWidth, int availableHeight, float pixelRatio) {
        double displayWidth = width * (double) pixelRatio;
        if (displayWidth <= 0 || height <= 0 || !Double.isFinite(displayWidth)) {
            return new FrameSize(availableWidth, availableHeight);
        }
        double scale = Math.min(availableWidth / displayWidth, (double) availableHeight / height);
        return new FrameSize((int) Math.round(displayWidth * scale), (int) Math.round(height * scale));
    }
}
