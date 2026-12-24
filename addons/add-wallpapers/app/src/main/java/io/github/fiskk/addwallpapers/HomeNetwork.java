package io.github.fiskk.addwallpapers;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;
import java.util.Enumeration;

/** This TV's address on the home network. */
final class HomeNetwork {
    private HomeNetwork() { }

    /** Null when the TV is on no network a phone could reach it through. */
    static InetAddress address() {
        InetAddress best = null;
        int bestRank = 0;
        try {
            Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
            if (all == null) return null;
            for (NetworkInterface network : Collections.list(all)) {
                if (!network.isUp() || network.isLoopback() || network.isPointToPoint()) continue;
                for (InetAddress address : Collections.list(network.getInetAddresses())) {
                    int rank = rank(network.getName(), address);
                    if (rank > bestRank) {
                        best = address;
                        bestRank = rank;
                    }
                }
            }
        } catch (SocketException unreadable) {
            return best;
        }
        return best;
    }

    /** How likely a phone in the same room is to reach an address: 0 is never, and a cable beats Wi-Fi. */
    static int rank(String network, InetAddress address) {
        if (!(address instanceof Inet4Address) || address.isLoopbackAddress() || address.isLinkLocalAddress()) return 0;
        // Wi-Fi Direct, tethering and the inside of a VPN are up on many TVs, with nobody at the other end.
        if (network.matches("(p2p|tun|ppp|rndis|ap|dummy|bt-pan).*")) return 0;
        int home = address.isSiteLocalAddress() ? 4 : 1;
        return home + (network.startsWith("eth") ? 2 : network.startsWith("wlan") ? 1 : 0);
    }
}
