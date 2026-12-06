package task;

import common.Task;
import common.TaskType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * Krijon detyrat "interesante". Per llojet qe mund te llogariten
 * (reverse, palindrome, prime, sort, word count) pergjigjja e sakte
 * llogaritet nga kodi, qe te mos kete gabime ne pyetje.
 */
public class TaskFactory {

    /** Nje detyre e gatshme bashke me pergjigjen e sakte. */
    public static class GeneratedTask {
        public final Task task;
        public final String answer;
        GeneratedTask(Task task, String answer) { this.task = task; this.answer = answer; }
    }

    /** Nje pyetje ne banke: lloji, teksti, pergjigjja (null = llogaritet), piket, koha. */
    private static class Q {
        final TaskType type; final String content; final String data; final String answer;
        Q(TaskType type, String content, String data, String answer) {
            this.type = type; this.content = content; this.data = data; this.answer = answer;
        }
    }

    private final List<Q> deck = new ArrayList<>();
    private int nextId = 1;
    private final Random random = new Random();

    public TaskFactory() {
        // ---- REVERSE: mesazhe sekrete te shkruara mbrapsht ----
        reverse("Intercepted packet! Decode this secret message", "retupmoc eht si krowten ehT");
        reverse("A hacker left this note in the server logs", "sgub on ,sdaerht oN");
        reverse("Decode the spy's last transmission", "ajnin si drowssap ehT");
        reverse("This is what the deadlock said", "uoy rof gnitiaw m'I ,em rof gnitiaw er'uoY");
        reverse("Message from the RMI registry", "9901 trop no uoy rof gnitiaw syawla m'I");

        // ---- PALINDROME: fraza te famshme dhe kurthe ----
        palindrome("A man, a plan, a canal: Panama");
        palindrome("Was it a car or a cat I saw?");
        palindrome("Never odd or even");
        palindrome("Distributed systems are fun");
        palindrome("Step on no pets");
        palindrome("Madam, in Eden, I'm Adam");
        palindrome("Race fast, safe racer");  // kurth: duket palindrom por nuk eshte
        palindrome("No lemon, no melon");
        palindrome("Mr. Owl ate my metal worm");
        palindrome("Eva, can I see bees in a cave?");
        palindrome("Rats live on no evil star");

        // ---- PRIME: numra me histori ----
        prime(2027, "2027, the year after this course ends");
        prime(91, "91 (looks prime... does it?)");
        prime(8191, "8191 = 2^13 - 1 (a Mersenne number)");
        prime(2047, "2047 = 2^11 - 1 (another Mersenne number!)");
        prime(561, "561, the first Carmichael number, famous for fooling prime tests");
        prime(1099, "1099, the default Java RMI registry port");
        prime(65537, "65537, the exponent used in almost every RSA key");
        prime(8000, "8000, the port of every server from our exercises");
        prime(1009, "1009, the first prime after 1000?");
        prime(443, "443, the HTTPS port");

        // ---- SORT: numra nga rrjetat ----
        sort("Sort these well-known port numbers (ascending)", 8080, 22, 443, 1099, 80, 5000, 21, 3306);
        sort("Sort these ping times in ms from fastest to slowest", 120, 8, 45, 300, 15, 67, 1);
        sort("Sort these thread IDs in the order they should be served", 42, 7, 19, 3, 88, 25);
        sort("Sort the years: Java (1995), first email (1971), WWW (1991), TCP/IP (1983), RMI (1997)",
                1995, 1971, 1991, 1983, 1997);

        // ---- WORD_COUNT: citate te famshme ----
        words("Leslie Lamport on distributed systems",
                "A distributed system is one in which the failure of a computer you didn't even know existed can render your own computer unusable.");
        words("Rule #1 of networking",
                "There are only two hard things in distributed systems: exactly-once delivery, guaranteed order of messages, and exactly-once delivery.");
        words("Peter Deutsch's first fallacy of distributed computing",
                "The network is reliable. Latency is zero. Bandwidth is infinite.");
        words("A programmer's confession",
                "I had a problem so I used threads now problems two I have.");

        // ---- ARITHMETIC: probleme me logjike ----
        math("A thread pool has 8 threads. Each request takes 250 ms. How many requests per second can it handle at most?", "32");
        math("A server accepts 3 new clients every second. After 20 seconds, 25 have disconnected. How many are still connected?", "35");
        math("A file of 600 MB is sent over a 100 Mbit/s link. How many seconds does it take? (1 byte = 8 bits)", "48");
        math("Solve: (17 + 3) * 4 - 6 / 2", "77");
        math("Solve: 2 + 3 * 4 ^ 2 (^ is power)", "50");
        math("A Semaphore starts with 3 permits. 5 threads call acquire(), then 2 call release(). How many threads are still waiting?", "0");
        math("10 laptops all connect to each other directly. How many connections are there in total?", "45");
        math("An IPv4 address has 32 bits. How many hosts fit in a /24 network (subtract network + broadcast address)?", "254");

        // ---- TRIVIA: rrjeta dhe Java ----
        trivia("Which Java class waits for incoming connections: Socket or ServerSocket?", "ServerSocket");
        trivia("What is the default port of the Java RMI registry?", "1099");
        trivia("Which protocol is connection-oriented: TCP or UDP?", "TCP");
        trivia("Which keyword makes a Java method usable by only one thread at a time?", "synchronized");
        trivia("What does the method serverSocket.accept() do when no client is connecting? (one word)", "blocks|block|waits|wait");
        trivia("Which interface must a class implement so it can be sent with ObjectOutputStream?", "Serializable|java.io.Serializable");
        trivia("What is the name of the situation where two threads wait for each other forever?", "deadlock");
        trivia("What IP address always means 'this computer'?", "127.0.0.1|localhost");
        trivia("Which exception do you get from readObject() when the other side closes the stream?", "EOFException|EOF");

        Collections.shuffle(deck, random);
    }

    public boolean hasNext() { return !deck.isEmpty(); }

    public int size() { return deck.size(); }

    /** Merr pyetjen e radhes (pa perseritje brenda nje loje). */
    public GeneratedTask next() {
        Q q = deck.remove(deck.size() - 1);
        int id = nextId++;
        switch (q.type) {
            case REVERSE:
                return make(id, q, "\"" + q.data + "\"", new StringBuilder(q.data).reverse().toString(),
                        5, 30, "Type the message the right way round");
            case PALINDROME:
                return make(id, q, "\"" + q.data + "\"", isPalindrome(q.data) ? "yes" : "no",
                        5, 15, "Ignore spaces/punctuation/case. Answer yes or no");
            case PRIME:
                return make(id, q, q.data, isPrime(Long.parseLong(q.answer)) ? "yes" : "no",
                        10, 25, "Answer yes or no");
            case SORT: {
                List<Integer> nums = Arrays.stream(q.data.split(",")).map(Integer::parseInt).collect(Collectors.toList());
                List<Integer> sorted = new ArrayList<>(nums);
                Collections.sort(sorted);
                String unsorted = nums.stream().map(String::valueOf).collect(Collectors.joining(" "));
                String ans = sorted.stream().map(String::valueOf).collect(Collectors.joining(" "));
                return make(id, q, unsorted, ans, 15, 40, "Numbers separated by spaces, smallest first");
            }
            case WORD_COUNT:
                return make(id, q, "\"" + q.data + "\"", String.valueOf(q.data.trim().split("\\s+").length),
                        10, 30, "A word = anything between spaces");
            case ARITHMETIC:
                return make(id, q, null, q.answer, 15, 45, "Answer with a number");
            case TRIVIA:
            default:
                return make(id, q, null, q.answer, 10, 20, "One word or number");
        }
    }

    private GeneratedTask make(int id, Q q, String data, String answer, int points, int seconds, String hint) {
        String content = data == null ? q.content
                : q.content + (q.content.endsWith("?") ? "" : ":") + "\n    " + data;
        // Pak variacion ne kohe qe raundet te mos jene identike
        int time = seconds + random.nextInt(6);
        return new GeneratedTask(new Task(id, q.type, content, points, time, hint), answer);
    }

    // ---------------------- Shtimi i pyetjeve ----------------------

    private void reverse(String intro, String reversedText) { deck.add(new Q(TaskType.REVERSE, intro, reversedText, null)); }
    private void palindrome(String phrase) { deck.add(new Q(TaskType.PALINDROME, "Is this a palindrome?", phrase, null)); }
    private void prime(long n, String story) { deck.add(new Q(TaskType.PRIME, "Is this number prime?", story, String.valueOf(n))); }
    private void words(String intro, String quote) { deck.add(new Q(TaskType.WORD_COUNT, "How many words? " + intro, quote, null)); }
    private void math(String question, String answer) { deck.add(new Q(TaskType.ARITHMETIC, question, null, answer)); }
    private void trivia(String question, String answer) { deck.add(new Q(TaskType.TRIVIA, question, null, answer)); }

    private void sort(String intro, int... nums) {
        String data = Arrays.stream(nums).mapToObj(String::valueOf).collect(Collectors.joining(","));
        deck.add(new Q(TaskType.SORT, intro, data, null));
    }

    // ---------------------- Llogaritjet ----------------------

    static boolean isPalindrome(String s) {
        String clean = s.toLowerCase().replaceAll("[^a-z0-9]", "");
        return new StringBuilder(clean).reverse().toString().equals(clean);
    }

    static boolean isPrime(long n) {
        if (n < 2) return false;
        for (long i = 2; i * i <= n; i++) {
            if (n % i == 0) return false;
        }
        return true;
    }
}
