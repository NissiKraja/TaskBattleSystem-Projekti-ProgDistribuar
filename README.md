# Distributed Task Battle System

A timed quiz battle between players on different laptops. Four independent Java services talk over the network with **Socket/ServerSocket** and **Java RMI**.

## Architecture

```
 Laptop 2                         Laptop 1                         Laptop 3 (and more)
+----------------+   socket   +-------------------------+  socket  +------------------+
|  Task Service  | ---------> |  Coordinator / Gateway  | <------> |  Solver Service  |
|  (creates      |  TASK,     |  port 5000              |  TASK,   |  (player: sees   |
|   challenges)  |  ROUND_END |  thread per connection, |  ANSWER, |   tasks, types   |
+----------------+            |  routes messages,       |  RESULT  |   answers)       |
        |                     |  detects disconnects    |          +------------------+
        | RMI                 +-------------------------+
        | registerTask()                  | RMI submitAnswer(), getScoreboard()
        v                                 v
+-----------------------------------------------------------+
|  Score Service (RMI registry, port 1099)                  |
|  validates answers, gives points, keeps the scoreboard,   |
|  saves it to scoreboard.txt                               |
+-----------------------------------------------------------+
```

The correct answer goes **only** from the Task Service to the Score Service (RMI). Players never receive it, so they can't cheat.

| Service | Package | Network | Threads |
|---|---|---|---|
| Score Service | `score` | RMI server (registry on 1099) | RMI runs every call on its own thread; `ConcurrentHashMap` + `synchronized` keep data safe |
| Gateway | `gateway` | `ServerSocket` on 5000, RMI client | one thread per connection from a cached thread pool |
| Task Service | `task` | `Socket` to Gateway, RMI client | main thread runs the game, a listener thread reads Gateway messages |
| Solver Service | `solver` | `Socket` to Gateway | listener thread, keyboard thread, `ScheduledExecutorService` countdown per task |
| shared | `common` | `Message`, `Task`, `ScoreRemote` (RMI interface), `Connection` (Object streams) | |

Messages are `Message` objects sent with `ObjectOutputStream`/`ObjectInputStream` (like the AES-Server and Serializimi exercises).

## Game rules

* Each round the Task Service sends one task to every player. A task has an **ID, type, content, points and time limit**.
* Correct answer in time = task points, **+5 bonus** for the first correct answer. Wrong or late = 0. One answer per task.
* After each round everyone sees the correct answer and the scoreboard. At the end the winner is announced.
* Task types: REVERSE (decode a secret message), PALINDROME, PRIME, SORT, WORD_COUNT, ARITHMETIC (network word problems), TRIVIA (Java and networking). 51 questions, no repeats in a game. Add your own in `task/TaskFactory.java`.

## How to run (VS Code)

Open the **TaskBattleSystem** folder itself in VS Code (File > Open Folder), not the parent folder.

1. Open `src/Server.java` and click **Run** above `main`. This starts the Score Service, the Gateway and the Task Service together, and prints this computer's IP.
2. Open `src/Client.java` and click **Run**. Press Enter for the IP if the server is on the same computer, otherwise type the IP the server printed. Type your name.
3. Run `Client.java` again for a second player (or run it on another laptop).

The game starts by itself 15 seconds after the first player joins, and a new game starts after each one ends.
Type your answer and press Enter. `#7 answer` answers task 7. `quit` leaves.

You can also pick "Server", "Client" or "Client 2" in the Run and Debug panel (the configs are in `.vscode/launch.json`).

### Running each service on its own (for the multi-laptop demo)

Every service still has its own `main`, so they are truly independent:

| Service | Main class | Arguments |
|---|---|---|
| Score Service | `score.ScoreService` | `[this laptop IP]` |
| Gateway | `gateway.GatewayService` | `[Score Service IP]` |
| Task Service | `task.TaskService` | `[Gateway IP] [Score IP] [rounds]`, then type `start` |
| Solver (player) | `Client` or `solver.SolverService` | `[Gateway IP] [name]` |

`Server.java` only starts the first three in one window for convenience. They still talk to each other only through the network (socket on port 5000 and RMI on port 1099), never by calling each other's code.

## If it doesn't connect

* Allow Java in **Windows Firewall** (the pop-up on first run, choose Private networks), or open TCP ports 5000 and 1099.
* Players on other laptops must type the IP that `Server.java` printed, and be on the same Wi-Fi.
* If you run the Score Service alone on another laptop, pass that laptop's own IP as its argument. Without it RMI may tell the others to connect to `127.0.0.1`.
* "Port already in use: 1099" means another RMI program (or an old Server) is still running. Stop it and run again.
* Some university Wi-Fi networks block laptop-to-laptop traffic. A phone hotspot works.

## Error handling to show in the demo

* Close a Client window mid-game: the Gateway logs the disconnect, removes the player, and the game continues for the others.
* Join with a name that is taken: `Could not join: The name 'Nisi' is already taken.`, and the client asks for another name.
* Answer after the timer: `Time's up for task #3!`, and a late answer is refused. The server also rejects late or duplicate answers itself (`Too late!`, `You already answered`).
* Type a wrong IP: the client says the server can't be reached instead of crashing.
* Running the services separately: stop the Score Service and players get `ERROR Score Service is offline. Answer not counted.`; stop the Task Service and players get `ERROR Task Service disconnected. Game paused.`
