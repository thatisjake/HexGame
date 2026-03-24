// Author: Yaswitha Mannava

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;

//  CODE FOR COMPUTER VS COMPUTER: Import Swing classes for mode selection dialog and Manager GUI
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public class Manager {
    private static final int BOARD_SIZE = 6;


    private final int port;
    private volatile boolean running = true;

    private final int[][] boardState = new int[BOARD_SIZE][BOARD_SIZE];
    private int currentPlayer = 1;
    private int winner = 0;

    //  CODE FOR COMPUTER VS COMPUTER: Flag to indicate if we are in computer vs computer mode
    private boolean computerMode = false;

    // CODE FOR COMPUTER VS HUMAN: Flag to indicate if we are in computer vs human mode
    // In this mode, Client-1 is a computer and Client-2 is a human
    private boolean computerVsHumanMode = false;

    private ClientHandler client1;
    private ClientHandler client2;
    private ServerSocket serverSocket;

    //  CODE FOR COMPUTER VS COMPUTER: Manager's own Hex panel and JFrame to display the board
    private Hex managerHexPanel;
    private JFrame managerFrame;

    public Manager(int port) {
        this.port = port;
    }

    //  CODE FOR COMPUTER VS COMPUTER: Set whether this is computer vs computer mode
    public void setComputerMode(boolean computerMode) {
        this.computerMode = computerMode;
    }

    // CODE FOR COMPUTER VS HUMAN: Set whether this is computer vs human mode
    public void setComputerVsHumanMode(boolean computerVsHumanMode) {
        this.computerVsHumanMode = computerVsHumanMode;
    }

    //  CODE FOR COMPUTER VS COMPUTER: Create the Manager's own GUI window to observe the game
    private void createManagerGui() {
        SwingUtilities.invokeLater(() -> {
            managerHexPanel = new Hex(null); // Manager is a spectator, no move listener needed
            managerFrame = new JFrame("Manager - Game Observer");
            managerFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            managerFrame.setSize(700, 700);
            managerFrame.add(managerHexPanel);
            managerFrame.setVisible(true);
        });
    }

    public void startServer() {
        //  CODE FOR COMPUTER VS COMPUTER: If in computer mode or computer vs human mode,
        // show the Manager's own board GUI so the manager can observe the game
        if (computerMode || computerVsHumanMode) {
            createManagerGui();
        }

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
            // Switch player after every single move (1 move per turn in all modes)
            currentPlayer = 3 - currentPlayer;
        }

        broadcastState();
    }

    private synchronized void broadcastState() {
        String msg = "STATE " + currentPlayer + " " + winner + " " + serializeBoard();
        broadcast(msg);

        //  CODE FOR COMPUTER VS COMPUTER: Also update the Manager's own GUI board
        //  CODE FOR COMPUTER VS HUMAN: Also update in computer vs human mode
        if ((computerMode || computerVsHumanMode) && managerHexPanel != null) {
            final int cp = currentPlayer;
            final int w = winner;
            // Make a copy of the board for thread safety
            final int[][] boardCopy = new int[BOARD_SIZE][BOARD_SIZE];
            for (int i = 0; i < BOARD_SIZE; i++) {
                System.arraycopy(boardState[i], 0, boardCopy[i], 0, BOARD_SIZE);
            }
            // Update the Manager's Hex panel (localPlayer = 0 means spectator)
            SwingUtilities.invokeLater(() -> managerHexPanel.applyServerState(boardCopy, cp, w, 0));
        }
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

        // CODE FOR COMPUTER VS COMPUTER: Close the Manager's GUI window on shutdown
        if (managerFrame != null) {
            SwingUtilities.invokeLater(() -> managerFrame.dispose());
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
        final int port = args.length > 0 ? Integer.parseInt(args[0]) : 6000;

        boolean serverOnly = args.length > 1 && "server-only".equalsIgnoreCase(args[1]);

        // CODE to Show a dialog box BEFORE the program runs to let the user choose
        // between "Human vs Human", "Computer vs Computer", or "Computer vs Human" mode.
        // This dialog appears before any game windows or server starts.
        String[] modeOptions = {"Human vs Human", "Computer vs Computer", "Computer vs Human"};
        int modeChoice = JOptionPane.showOptionDialog(
            null,
            "Select Game Mode:",
            "Hex Game - Mode Selection",
            JOptionPane.DEFAULT_OPTION,
            JOptionPane.QUESTION_MESSAGE,
            null,
            modeOptions,
            modeOptions[0]
        );

        //  If the user closes the dialog without choosing, exit the program
        if (modeChoice == JOptionPane.CLOSED_OPTION) {
            System.out.println("No mode selected. Exiting.");
            System.exit(0);
        }

        //  Determine which mode was selected
        // modeChoice 0 = Human vs Human, 1 = Computer vs Computer, 2 = Computer vs Human
        boolean isComputerMode = (modeChoice == 1);
        boolean isComputerVsHumanMode = (modeChoice == 2);

        Manager manager = new Manager(port);

        //  Tell the manager which mode we are in
        manager.setComputerMode(isComputerMode);
        // CODE FOR COMPUTER VS HUMAN: Tell the manager if computer vs human mode is selected
        manager.setComputerVsHumanMode(isComputerVsHumanMode);

        Thread serverThread = new Thread(manager::startServer, "Manager-Server");
        serverThread.start();

        try {
            Thread.sleep(250);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        if (!serverOnly) {
            if (isComputerMode) {
                //  CODE FOR COMPUTER VS COMPUTER: Launch two ComputerClient instances
                // instead of human Client instances. Each ComputerClient has its own screen
                // and automatically makes 1 random move per turn.
                new ComputerClient("Client-1", "localhost", port).start();
                new ComputerClient("Client-2", "localhost", port).start();
            } else if (isComputerVsHumanMode) {
                //  CODE FOR COMPUTER VS HUMAN: Launch one ComputerClient as Player 1
                // (auto-plays 1 random move per turn) and one human Client as Player 2
                // (human clicks to make 1 move per turn). Manager also shows its own board.
                new ComputerClient("Client-1", "localhost", port).start();
                new Client("Client-2", "localhost", port).start();
            } else {
                // Original human vs human mode: launch two human Client instances (unchanged)
                new Client("Client-1", "localhost", port).start();
                new Client("Client-2", "localhost", port).start();
            }
        }

        try {
            serverThread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
