package gateway;

import common.AnswerResult;
import common.Connection;
import common.Log;
import common.Message;
import common.MessageType;
import common.Role;
import common.ScoreRemote;

import java.io.EOFException;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * COORDINATOR / GATEWAY SERVICE.
 * - Pranon lidhje me ServerSocket (nje thread per cdo lidhje, nga thread pool).
 * - Regjistron sherbimet (Task Service dhe Solver-at).
 * - Rruton mesazhet: TASK -> te gjithe Solver-at, ANSWER -> Score Service (RMI).
 * - Zbulon klientet e shkeputur dhe dergon mesazhe gabimi.
 *
 * Perdorimi: java -cp bin gateway.GatewayService [scoreHost] [port]
 */
public class GatewayService {
    static final String NAME = "GATEWAY";
    public static final int DEFAULT_PORT = 5000;

    private final Map<String, Connection> solvers = new ConcurrentHashMap<>();
    private volatile Connection taskService;
    private final String scoreHost;
    private volatile ScoreRemote score;
    private final AtomicInteger connectionCounter = new AtomicInteger();
    /** Behet 0 kur ServerSocket eshte gati (Server.java pret per kete). */
    public static final java.util.concurrent.CountDownLatch READY = new java.util.concurrent.CountDownLatch(1);

    public GatewayService(String scoreHost) {
        this.scoreHost = scoreHost;
    }

    public static void main(String[] args) {
        String scoreHost = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : DEFAULT_PORT;
        new GatewayService(scoreHost).start(port);
    }

    void start(int port) {
        connectToScoreService();
        ExecutorService pool = Executors.newCachedThreadPool();
        try (ServerSocket server = new ServerSocket(port)) {
            Log.info(NAME, "Gateway listening on port " + port + ". Waiting for services...");
            READY.countDown();
            while (true) {
                Socket socket = server.accept();
                int no = connectionCounter.incrementAndGet();
                pool.execute(() -> {
                    Thread.currentThread().setName("conn-" + no);
                    handle(socket);
                });
            }
        } catch (IOException e) {
            Log.error(NAME, "Server error: " + e.getMessage());
        } finally {
            pool.shutdownNow();
        }
    }

    /** Gjen Score Service ne RMI registry. Provon perseri nese nuk eshte gati. */
    private synchronized ScoreRemote connectToScoreService() {
        if (score != null) return score;
        try {
            Registry registry = LocateRegistry.getRegistry(scoreHost, ScoreRemote.REGISTRY_PORT);
            score = (ScoreRemote) registry.lookup(ScoreRemote.SERVICE_NAME);
            score.getScoreboard(); // test i lidhjes
            Log.info(NAME, "Score Service registered (RMI at " + scoreHost + ":" + ScoreRemote.REGISTRY_PORT + ")");
        } catch (Exception e) {
            score = null;
            Log.error(NAME, "Score Service not reachable at " + scoreHost + " (" + e.getMessage()
                    + "). Will retry when needed.");
        }
        return score;
    }

    /** Thirret kur nje thirrje RMI deshton: harro referencen qe te provohet perseri. */
    private void scoreFailed(RemoteException e) {
        Log.error(NAME, "Score Service call failed: " + e.getMessage());
        score = null;
    }

    // ---------------------- Nje lidhje ----------------------

    private void handle(Socket socket) {
        Connection conn;
        try {
            conn = new Connection(socket);
        } catch (IOException e) {
            Log.error(NAME, "Handshake failed: " + e.getMessage());
            return;
        }
        Log.info(NAME, "New connection from " + conn.remoteAddress());

        String name = null;
        Role role = null;
        try {
            // Mesazhi i pare duhet te jete REGISTER
            Message first = conn.receive();
            if (first.getType() != MessageType.REGISTER) {
                conn.send(Message.of(MessageType.ERROR, NAME, "First message must be REGISTER"));
                return;
            }
            role = Role.valueOf(first.getText());
            name = first.getSender().trim();
            if (!register(conn, role, name)) return;

            // Lexo mesazhe derisa klienti te shkeputet
            while (true) {
                Message m = conn.receive();
                Log.info(NAME, "Received " + m);
                route(conn, role, name, m);
            }
        } catch (EOFException | SocketException e) {
            // Klienti e mbylli lidhjen ose u shkeput papritur
        } catch (IOException | ClassNotFoundException | IllegalArgumentException e) {
            Log.error(NAME, "Error with " + conn.remoteAddress() + ": " + e.getMessage());
        } finally {
            if (name != null && role != null) unregister(conn, role, name);
            conn.close();
        }
    }

    private boolean register(Connection conn, Role role, String name) throws IOException {
        if (role == Role.TASK_SERVICE) {
            if (taskService != null) {
                conn.send(Message.of(MessageType.ERROR, NAME, "A Task Service is already connected."));
                Log.error(NAME, "Rejected second Task Service from " + conn.remoteAddress());
                return false;
            }
            taskService = conn;
            conn.send(Message.of(MessageType.REGISTERED, NAME, "Task Service registered. Players online: " + solvers.size()));
            Log.info(NAME, "Task Service registered from " + conn.remoteAddress());
            return true;
        }

        // SOLVER
        if (name.isEmpty() || name.length() > 12 || !name.matches("[A-Za-z0-9_]+")) {
            conn.send(Message.of(MessageType.ERROR, NAME, "Name must be 1-12 letters/digits."));
            return false;
        }
        if (solvers.putIfAbsent(name, conn) != null) {
            conn.send(Message.of(MessageType.ERROR, NAME, "The name '" + name + "' is already taken."));
            Log.error(NAME, "Rejected duplicate player name '" + name + "'");
            return false;
        }
        ScoreRemote s = connectToScoreService();
        if (s != null) {
            try { s.addPlayer(name); } catch (RemoteException e) { scoreFailed(e); }
        }
        conn.send(Message.of(MessageType.REGISTERED, NAME, "Welcome " + name + "! Waiting for the game to start..."));
        Log.info(NAME, "Player '" + name + "' joined from " + conn.remoteAddress() + ". Players online: " + solvers.size());
        broadcast(Message.of(MessageType.INFO, NAME, name + " joined the battle (" + solvers.size() + " players)."), name);
        notifyTaskService(Message.of(MessageType.INFO, NAME, "PLAYERS " + solvers.size()));
        return true;
    }

    private void unregister(Connection conn, Role role, String name) {
        if (role == Role.TASK_SERVICE) {
            if (taskService == conn) {
                taskService = null;
                Log.error(NAME, "Task Service disconnected!");
                broadcast(Message.of(MessageType.ERROR, NAME, "Task Service disconnected. Game paused."), null);
            }
            return;
        }
        if (solvers.remove(name, conn)) {
            Log.info(NAME, "Player '" + name + "' disconnected. Players online: " + solvers.size());
            ScoreRemote s = score;
            if (s != null) {
                try { s.removePlayer(name); } catch (RemoteException e) { scoreFailed(e); }
            }
            broadcast(Message.of(MessageType.INFO, NAME, name + " left the battle."), null);
            notifyTaskService(Message.of(MessageType.INFO, NAME, "PLAYERS " + solvers.size()));
        }
    }

    // ---------------------- Rrutimi ----------------------

    private void route(Connection from, Role role, String name, Message m) throws IOException {
        switch (m.getType()) {
            case GAME_START:
            case TASK:
            case INFO:
                if (role != Role.TASK_SERVICE) { deny(from, m); return; }
                if (m.getType() == MessageType.GAME_START) resetScores();
                if (solvers.isEmpty()) {
                    from.send(Message.of(MessageType.ERROR, NAME, "No players connected."));
                    return;
                }
                int sent = broadcast(m, null);
                Log.info(NAME, "Routed " + m.getType() + (m.getTask() != null ? " #" + m.getTaskId() : "") + " to " + sent + " player(s)");
                break;

            case ROUND_END:
            case GAME_OVER:
                if (role != Role.TASK_SERVICE) { deny(from, m); return; }
                broadcastResults(m);
                break;

            case ANSWER:
                if (role != Role.SOLVER) { deny(from, m); return; }
                forwardAnswer(from, name, m);
                break;

            default:
                from.send(Message.of(MessageType.ERROR, NAME, "Unsupported message type: " + m.getType()));
                Log.error(NAME, "Unsupported message " + m.getType() + " from " + name);
        }
    }

    private void deny(Connection from, Message m) throws IOException {
        from.send(Message.of(MessageType.ERROR, NAME, "You are not allowed to send " + m.getType()));
    }

    /** Dergon pergjigjen te Score Service me RMI dhe i kthen rezultatin lojtarit. */
    private void forwardAnswer(Connection from, String player, Message m) throws IOException {
        ScoreRemote s = connectToScoreService();
        if (s == null) {
            from.send(Message.of(MessageType.ERROR, NAME, "Score Service is offline. Answer not counted."));
            return;
        }
        try {
            AnswerResult r = s.submitAnswer(player, m.getTaskId(), m.getAnswer());
            MessageType type = r.isError() ? MessageType.ERROR : MessageType.RESULT;
            from.send(Message.of(type, NAME, r.getMessage()).withTaskId(m.getTaskId()));
            Log.info(NAME, "Result for " + player + " on #" + m.getTaskId() + ": " + r.getStatus());
        } catch (RemoteException e) {
            scoreFailed(e);
            from.send(Message.of(MessageType.ERROR, NAME, "Score Service error. Answer not counted."));
        }
    }

    /** Ne fund te raundit/lojes: shto pergjigjen e sakte dhe tabelen e pikeve. */
    private void broadcastResults(Message m) {
        StringBuilder text = new StringBuilder();
        if (m.getText() != null) text.append(m.getText()).append("\n");
        ScoreRemote s = connectToScoreService();
        if (s != null) {
            try {
                if (m.getType() == MessageType.ROUND_END) {
                    text.append("Correct answer for #").append(m.getTaskId()).append(": ")
                            .append(s.revealAnswer(m.getTaskId()).replace("|", " / ")).append("\n");
                } else {
                    String leader = s.getLeader();
                    text.append("WINNER: ").append(leader == null ? "nobody scored this time" : leader).append("\n");
                }
                text.append("SCOREBOARD\n").append(s.getScoreboard());
            } catch (RemoteException e) {
                scoreFailed(e);
                text.append("(scoreboard unavailable)");
            }
        }
        Message out = Message.of(m.getType(), NAME, text.toString()).withTaskId(m.getTaskId());
        broadcast(out, null);
        notifyTaskService(Message.of(MessageType.SCOREBOARD, NAME, text.toString()));
        Log.info(NAME, "Sent " + m.getType() + " + scoreboard to " + solvers.size() + " player(s)");
    }

    private void resetScores() {
        ScoreRemote s = connectToScoreService();
        if (s == null) return;
        try {
            s.resetScores();
            for (String p : solvers.keySet()) s.addPlayer(p);
        } catch (RemoteException e) {
            scoreFailed(e);
        }
    }

    /** Dergon te gjithe Solver-at (pervec 'except'). Kthen sa e moren. */
    private int broadcast(Message m, String except) {
        int count = 0;
        for (Map.Entry<String, Connection> e : solvers.entrySet()) {
            if (e.getKey().equals(except)) continue;
            try {
                e.getValue().send(m);
                count++;
            } catch (IOException ex) {
                // Shkeputja do te pastrohet nga thread-i i atij klienti
                Log.error(NAME, "Could not send to " + e.getKey() + ": " + ex.getMessage());
                e.getValue().close();
            }
        }
        return count;
    }

    private void notifyTaskService(Message m) {
        Connection ts = taskService;
        if (ts == null) return;
        try {
            ts.send(m);
        } catch (IOException e) {
            Log.error(NAME, "Could not notify Task Service: " + e.getMessage());
        }
    }
}
