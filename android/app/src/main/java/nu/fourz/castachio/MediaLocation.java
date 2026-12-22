package nu.fourz.castachio;

import java.net.URI;
import java.net.URISyntaxException;

record MediaLocation(String address) {
    private static final int MAX_PORT = 65535;

    boolean supported() {
        try {
            URI uri = new URI(address);
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getRawUserInfo() == null
                    && uri.getPort() != 0 && uri.getPort() <= MAX_PORT;
        } catch (URISyntaxException invalid) {
            return false;
        }
    }
}
