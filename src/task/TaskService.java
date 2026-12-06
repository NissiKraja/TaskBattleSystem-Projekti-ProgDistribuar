package task;

import common.Connection;
import common.Log;
import common.Message;
import common.MessageType;
import common.Role;
import common.ScoreRemote;
import common.Task;

import java.io.IOException;
import java.net.Socket;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * TASK SERVICE.
 * Krijon detyrat, ia regjistron pergjigjen e sakte Score Service-it (RMI)
 * dhe ia dergon detyren Gateway-t me socket, qe ta shperndaje te lojtaret.
 *
 * Perdorimi: java -cp bin task.TaskService [gatewayHost] [scoreHost] [rounds]
 * Ne console shkruaj: start  (ose: start 8), players, quit
 */
public class TaskService {
    private static final String NAME = "TASK";
    private static final int PAUSE_BETWEEN_ROUNDS_SECONDS = 5;

    private final AtomicInteger players = new AtomicInteger();
    private volatile boolean connected = true;
    private Connection gateway;
    private ScoreRemote score;

    public static void main(String[] args) {
        String gatewayHost = args.length > 0 ? args[0] : "localhost";
        String scoreHost = args.length > 1 ? args[1] : gatewayHost;
        int rounds = args.length > 2 ? Integer.parseInt(args[2]) : 6;
        new TaskService().run(gatewayHost, scoreHost, rounds, false);
    }

    /** Sa sekonda pritet per lojtare te tjere para se te filloje loja automatike. */
    private static final int LOBBY_SECONDS = 15;

    /**
     * @param auto true = lojerat fillojne vete sapo lidhet nje lojtar (perdoret nga Server.java),
     *             false = pret komanden "start" ne console.
     */
    public void run(String gatewayHost, String scoreHost, int defaultRounds, boolean auto) {
        try {
            Registry registry = LocateRegistry.getRegistry(scoreHost, ScoreRemote.REGISTRY_PORT);
            score = (ScoreRemote) registry.lookup(ScoreRemote.SERVICE_NAME);
            Log.info(NAME, "Connected to Score Service via RMI at " + scoreHost);

            gateway = new Connection(new Socket(gatewayHost, gatewayPort()));
            gateway.send(Message.of(MessageType.REGISTER, "TaskService", Role.TASK_SERVICE.name()));
            Message reply = gateway.receive();
            if (reply.getType() != MessageType.REGISTERED) {
                Log.error(NAME, "Gateway refused registration: " + reply.getText());
                return;
            }
            Log.info(NAME, reply.getText());
            String count = reply.getText().replaceAll(".*Players online: ", "").trim();
            if (count.matches("\\d+")) players.set(Integer.parseInt(count));
        } catch (Exception e) {
            Log.error(NAME, "Could not start: " + e.getMessage());
            Log.error(NAME, "Is the Score Service running on " + scoreHost + " and the Gateway on " + gatewayHost + "?");
            return;
        }

        Thread listener = new Thread(this::listen, "gateway-listener");
        listener.setDaemon(true);
        listener.start();

        if (auto) {
            autoLoop(defaultRounds);
            return;
        }

        System.out.println("\nCommands: start [rounds]  |  players  |  quit");
        Scanner in = new Scanner(System.in);
        while (connected && in.hasNextLine()) {
            String[] cmd = in.nextLine().trim().split("\\s+");
            switch (cmd[0].toLowerCase()) {
                case "start":
                    int rounds = cmd.length > 1 ? Integer.parseInt(cmd[1]) : defaultRounds;
                    playGame(rounds);
                    System.out.println("\nCommands: start [rounds]  |  players  |  quit");
                    break;
                case "players":
                    System.out.println("Players online: " + players.get());
                    break;
                case "quit":
                    gateway.close();
                    return;
                case "":
                    break;
                default:
                    System.out.println("Unknown command. Use: start [rounds], players, quit");
            }
        }
        gateway.close();
    }

    /** Modaliteti automatik: pret lojtare, numeron 15 sekonda, luan, perserit. */
    private void autoLoop(int rounds) {
        Log.info(NAME, "Auto mode: a game starts " + LOBBY_SECONDS + "s after the first player joins.");
        while (connected) {
            while (connected && players.get() == 0) sleep(1);
            try {
                gateway.send(Message.of(MessageType.INFO, "TaskService",
                        "Next game starts in " + LOBBY_SECONDS + " seconds. Waiting for more players..."));
            } catch (IOException e) {
                return;
            }
            Log.info(NAME, "Lobby open, game starts in " + LOBBY_SECONDS + "s");
            sleep(LOBBY_SECONDS);
            playGame(rounds);
            sleep(PAUSE_BETWEEN_ROUNDS_SECONDS * 2);
        }
    }

    /** Thread qe degjon mesazhet nga Gateway (numri i lojtareve, gabime, tabela). */
    private void listen() {
        try {
            while (true) {
                Message m = gateway.receive();
                if (m.getType() == MessageType.INFO && m.getText().startsWith("PLAYERS ")) {
                    players.set(Integer.parseInt(m.getText().substring(8).trim()));
                    Log.info(NAME, "Players online: " + players.get());
                } else if (m.getType() == MessageType.SCOREBOARD) {
                    System.out.println(m.getText());
                } else {
                    Log.info(NAME, "Gateway says: " + m.getType() + " " + m.getText());
                }
            }
        } catch (IOException | ClassNotFoundException e) {
            connected = false;
            Log.error(NAME, "Lost connection to Gateway. Stopping.");
            System.exit(1);
        }
    }

    private void playGame(int rounds) {
        if (players.get() == 0) {
            Log.error(NAME, "No players connected yet. Start some Solver services first.");
            return;
        }
        TaskFactory factory = new TaskFactory();
        rounds = Math.min(rounds, factory.size());
        try {
            gateway.send(Message.of(MessageType.GAME_START, "TaskService",
                    "TASK BATTLE begins! " + rounds + " rounds. Fastest correct answer gets a bonus."));
            Log.info(NAME, "Game started with " + players.get() + " player(s), " + rounds + " rounds");
            sleep(3);

            for (int round = 1; round <= rounds && connected; round++) {
                if (players.get() == 0) {
                    Log.info(NAME, "All players left. Game cancelled.");
                    return;
                }
                TaskFactory.GeneratedTask g = factory.next();
                Task t = g.task;
                score.registerTask(t, g.answer);           // RMI: pergjigjja shkon vetem te Score Service
                gateway.send(Message.task("TaskService", t)); // Socket: detyra shkon te lojtaret
                Log.info(NAME, "Round " + round + "/" + rounds + ": sent " + t);

                sleep(t.getTimeLimitSeconds() + 2);           // prit sa zgjat detyra (+ vonesa e rrjetit)
                gateway.send(Message.of(MessageType.ROUND_END, "TaskService",
                        "Round " + round + "/" + rounds + " is over!").withTaskId(t.getId()));
                Log.info(NAME, "Round " + round + " ended");
                if (round < rounds) sleep(PAUSE_BETWEEN_ROUNDS_SECONDS);
            }
            gateway.send(Message.of(MessageType.GAME_OVER, "TaskService", "GAME OVER!"));
            Log.info(NAME, "Game over");
        } catch (IOException e) {
            Log.error(NAME, "Game stopped, network error: " + e.getMessage());
        }
    }

    private static int gatewayPort() {
        return Integer.getInteger("gateway.port", 5000);
    }

    private static void sleep(int seconds) {
        try {
            Thread.sleep(seconds * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
