import common.Log;
import gateway.GatewayService;
import score.ScoreService;
import task.TaskService;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

/**
 * SERVER - nis me nje "Run" te gjitha sherbimet e serverit:
 *   1. Score Service   (Java RMI, porti 1099)
 *   2. Gateway Service (ServerSocket, porti 5000)
 *   3. Task Service    (lidhet me Gateway me Socket dhe me Score Service me RMI)
 *
 * Jane 3 sherbime te pavarura (secili ka main-in e vet dhe mund te niset vete ne
 * nje laptop tjeter). Ketu thjesht nisen bashke qe te mos duhet te hapesh 3 dritare.
 * Ato komunikojne vetem permes rrjetit (socket + RMI), jo duke thirrur njeri-tjetrin direkt.
 *
 * Lojtaret nisin Client.java. Loja fillon vete 15 sekonda pasi lidhet lojtari i pare.
 */
public class Server {
    public static void main(String[] args) throws Exception {
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 6;

        System.out.println("=============================================");
        System.out.println("   DISTRIBUTED TASK BATTLE SYSTEM - SERVER");
        System.out.println("=============================================");

        // 1. Score Service (RMI)
        ScoreService.main(new String[0]);

        // 2. Gateway ne thread-in e vet (accept() bllokon)
        Thread gateway = new Thread(() -> GatewayService.main(new String[]{"localhost"}), "gateway-main");
        gateway.start();
        if (!GatewayService.READY.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
            Log.error("SERVER", "Gateway did not start. Is port " + GatewayService.DEFAULT_PORT + " already in use?");
            System.exit(1);
        }

        // 3. Task Service ne modalitet automatik
        Thread task = new Thread(() -> new TaskService().run("localhost", "localhost", rounds, true), "task-main");
        task.start();

        Thread.sleep(1000);
        System.out.println();
        System.out.println("=============================================");
        System.out.println(" Server is ready! Players now run Client.java");
        System.out.println(" On this computer, press Enter for the IP.");
        System.out.println(" On other laptops, type one of these IPs:");
        for (String ip : localIps()) System.out.println("     " + ip);
        System.out.println("=============================================");
        System.out.println();
    }

    /** IP-te e ketij kompjuteri ne rrjetin lokal (Wi-Fi / LAN). */
    private static java.util.List<String> localIps() {
        java.util.List<String> ips = new java.util.ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        ips.add(a.getHostAddress() + "   (" + ni.getDisplayName() + ")");
                    }
                }
            }
        } catch (Exception ignored) { }
        if (ips.isEmpty()) ips.add("(none found - run ipconfig)");
        return ips;
    }
}
