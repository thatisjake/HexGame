import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;

public class Manager {
    private static final int BOARD_SIZE = 6;

    private final int port;
    private volatile boolean running = true;

    private final int[][] boardState = new int[BOARD_SIZE][BOARD_SIZE];
    private int currentPlayer = 1;
    private int winner = 0;

    private ClientHandler client1;
    private ClientHandler client2;
    private ServerSocket serverSocket;

    public Manager(int port) {
        this.port = port;
    }

    public void startServer() {
        try (ServerSocket server = new ServerSocket(port)) {
            this.serverSocket = server;
            System.out.println("[Manager] Listening on port " + port);

            int connected = 0;
            while (running && connected < 2) {
                Socket socket = server.accept();
                ClientHandler handler = new ClientHandler(socket);
                handler.start();
                connected++;
            }
        } catch (IOException e) {
            if (running) {
                System.out.println("[Manager] server error: " + e.getMessage());
            }
        }
    }

    public synchronized void assignClient(String clientId, ClientHandler handler) {
        if ("Client-1".equals(clientId)) {
            client1 = handler;
            handler.playerNumber = 1;
        } else if ("Client-2".equals(clientId)) {
            client2 = handler;
            handler.playerNumber = 2;
        } else {
            handler.playerNumber = 0;
        }

        handler.send("ASSIGN " + handler.playerNumber);
        handler.send("INFO Connected as " + clientId);

        if (bothClientsConnected()) {
            broadcast("INFO Both clients connected. Game started.");
            broadcastState();
        }
    }

    public void sendToClient1(String message) {
        if (client1 != null) {
            client1.send(message);
        }
    }

    public void sendToClient2(String message) {
        if (client2 != null) {
            client2.send(message);
        }
    }

    public void broadcast(String message) {
        if (client1 != null) {
            client1.send(message);
        }
        if (client2 != null) {
            client2.send(message);
        }
    }

    public void receiveFromClient(String clientId, String message) {
        System.out.println("[Manager] from " + clientId + ": " + message);
    }

    private synchronized void resetGame() {
        for (int q = 0; q < BOARD_SIZE; q++) {
            for (int r = 0; r < BOARD_SIZE; r++) {
                boardState[q][r] = 0;
            }
        }
        currentPlayer = 1;
        winner = 0;
        broadcast("INFO Board reset. New game started.");
        broadcastState();
    }

    private synchronized void processMove(ClientHandler handler, int q, int r) {
        if (winner != 0) {
            handler.send("ERROR Game is already over.");
            return;
        }

        if (!bothClientsConnected()) {
            handler.send("ERROR Waiting for both clients to connect.");
            return;
        }

        if (handler.playerNumber != currentPlayer) {
            handler.send("ERROR Not your turn.");
            return;
        }

        if (q < 0 || q >= BOARD_SIZE || r < 0 || r >= BOARD_SIZE) {
            handler.send("ERROR Move out of bounds.");
            return;
        }

        if (boardState[q][r] != 0) {
            handler.send("ERROR Cell is already occupied.");
            return;
        }

        boardState[q][r] = handler.playerNumber;

        if (checkWin(handler.playerNumber)) {
            winner = handler.playerNumber;
            broadcast("INFO Player " + winner + " wins.");
        } else {
            currentPlayer = 3 - currentPlayer;
        }

        broadcastState();
    }

    private synchronized void broadcastState() {
        String msg = "STATE " + currentPlayer + " " + winner + " " + serializeBoard();
        broadcast(msg);
    }

    private synchronized String serializeBoard() {
        StringBuilder sb = new StringBuilder();
        for (int q = 0; q < BOARD_SIZE; q++) {
            for (int r = 0; r < BOARD_SIZE; r++) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(boardState[q][r]);
            }
        }
        return sb.toString();
    }

    private boolean checkWin(int player)
    {
        for(int i = 0; i < BOARD_SIZE; i++)
        {
            if(player == 1 && boardState[0][i] == player)
            {
                boolean[][] visited = new boolean[BOARD_SIZE][BOARD_SIZE];
                if(DFS(new HexCoordinate(0, i), player, visited))
                {
                    return true;
                }
            }
            else if(player == 2 && boardState[i][0] == player)
            {
                boolean[][] visited = new boolean[BOARD_SIZE][BOARD_SIZE];
                if(DFS(new HexCoordinate(i, 0), player, visited))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean DFS(HexCoordinate start, int player, boolean[][] visited)
    {
        visited[start.q][start.r] = true;

        if(player == 1 && start.q == BOARD_SIZE - 1)
        {
            return true;
        }
        else if(player == 2 && start.r == BOARD_SIZE - 1)
        {
            return true;
        }

        for(HexCoordinate neighbor : start.getNeighbors())
        {
            if(neighbor.q >= 0 && neighbor.q < BOARD_SIZE && neighbor.r >= 0 && neighbor.r < BOARD_SIZE)
            {
                if(!visited[neighbor.q][neighbor.r] && boardState[neighbor.q][neighbor.r] == player)
                {
                    if(DFS(neighbor, player, visited))
                    {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    public synchronized boolean bothClientsConnected() {
        return client1 != null && client2 != null;
    }

    public void shutdown() {
        running = false;

        if (client1 != null) {
            client1.closeHandler();
        }
        if (client2 != null) {
            client2.closeHandler();
        }

        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private class ClientHandler extends Thread {
        private final Socket socket;
        private PrintWriter out;
        private String clientId = "Unknown";
        private int playerNumber = 0;

        private ClientHandler(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
                out = new PrintWriter(socket.getOutputStream(), true);

                clientId = in.readLine();
                if (clientId == null) {
                    return;
                }

                assignClient(clientId, this);
                System.out.println("[Manager] " + clientId + " connected.");

                String line;
                while ((line = in.readLine()) != null) {
                    receiveFromClient(clientId, line);

                    if (line.startsWith("MOVE ")) {
                        String[] parts = line.split(" ");
                        if (parts.length == 3) {
                            try {
                                int q = Integer.parseInt(parts[1]);
                                int r = Integer.parseInt(parts[2]);
                                processMove(this, q, r);
                            } catch (NumberFormatException e) {
                                send("ERROR Invalid move format.");
                            }
                        } else {
                            send("ERROR Use: MOVE q r");
                        }
                    } else if ("RESET".equals(line)) {
                        resetGame();
                    } else if ("EXIT".equals(line)) {
                        broadcast("INFO " + clientId + " ended the game.");
                        broadcast("SHUTDOWN");
                        shutdown();
                        break;
                    }
                }
            } catch (IOException e) {
                if (running) {
                    System.out.println("[Manager] handler error for " + clientId + ": " + e.getMessage());
                }
            } finally {
                closeHandler();
                receiveFromClient(clientId, "Disconnected.");
            }
        }

        private synchronized void send(String message) {
            if (out != null) {
                out.println(message);
            }
        }

        private void closeHandler() {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    public static void main(String[] args) {
        final int port = args.length > 0 ? Integer.parseInt(args[0]) : 5000;
        Manager manager = new Manager(port);

        boolean serverOnly = args.length > 1 && "server-only".equalsIgnoreCase(args[1]);

        Thread serverThread = new Thread(manager::startServer, "Manager-Server");
        serverThread.start();

        try {
            Thread.sleep(250);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        if (!serverOnly) {
            new Client("Client-1", "localhost", port).start();
            new Client("Client-2", "localhost", port).start();
        }

        try {
            serverThread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
