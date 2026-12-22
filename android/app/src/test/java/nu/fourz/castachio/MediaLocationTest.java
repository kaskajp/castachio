package nu.fourz.castachio;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class MediaLocationTest {
    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:7000/master.m3u8", "https://[::1]/clip.mp4"})
    void supported_httpStreams_allowsNetworkPlayback(String url) {
        assertTrue(new MediaLocation(url).supported());
    }

    @ParameterizedTest
    @ValueSource(strings = {"file://localhost/private", "http:///missing-host", "http://user@host/",
            "http://host:0/", "http://host:65536/", "http://host/invalid%escape"})
    void supported_unsafeOrMalformedSource_rejectsPlayback(String url) {
        assertFalse(new MediaLocation(url).supported());
    }
}
