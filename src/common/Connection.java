package common;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;

/**
 * Mbeshtjell nje Socket me ObjectOutputStream/ObjectInputStream.
 * send() eshte synchronized: disa thread-e mund te shkruajne ne te njejtin socket.
 */
public class Connection implements AutoCloseable {
    private final Socket socket;
    private final ObjectOutputStream out;
    private final ObjectInputStream in;

    public Connection(Socket socket) throws IOException {
        this.socket = socket;
        // Rendi ka rendesi: krijo dhe flush output-in para input-it, perndryshe te dyja palet bllokohen.
        this.out = new ObjectOutputStream(socket.getOutputStream());
        this.out.flush();
        this.in = new ObjectInputStream(socket.getInputStream());
    }

    public synchronized void send(Message m) throws IOException {
        out.writeObject(m);
        out.reset(); // mos ruaj cache te objekteve te vjetra
        out.flush();
    }

    public Message receive() throws IOException, ClassNotFoundException {
        return (Message) in.readObject();
    }

    public String remoteAddress() {
        return socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
    }

    @Override
    public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }
}
