package nu.fourz.castachio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class FrameSizeTest {
    @Test void fit_portraitPhoneVideo_pillarboxesOnTv() {
        assertEquals(new FrameSize(608, 1080), new FrameSize(1080, 1920).fit(1920, 1080, 1));
    }

    @Test void fit_widescreenFilm_letterboxesOnTv() {
        assertEquals(new FrameSize(1920, 800), new FrameSize(3840, 1600).fit(1920, 1080, 1));
    }

    @Test void fit_anamorphicVideo_preservesDisplayAspectRatio() {
        assertEquals(new FrameSize(1440, 1080), new FrameSize(720, 576).fit(1920, 1080, 16f / 15));
    }

    @Test void fit_unknownVideoDimensions_keepsExistingViewport() {
        assertEquals(new FrameSize(1280, 720), new FrameSize(0, 0).fit(1280, 720, 1));
    }
}
