// Author: Yaswitha Mannava & Jacob Miller (For just the computer AI)
//
// CODE FOR COMPUTER VS COMPUTER: This is the ComputerClient class.
// Purpose: Acts as an automated computer player for the Hex game. It connects
//          to the Manager server over TCP (just like a human Client), but instead
//          of waiting for mouse clicks, it automatically picks a random empty cell
//          and sends a move each turn. Each ComputerClient has its own GUI window
//          that displays the current board state so observers can watch the game.
//
// Inputs:  - id: A string identifier for this client (e.g., "Client-1" or "Client-2").
//          - host: The hostname of the Manager server (e.g., "localhost").
//          - port: The TCP port number the Manager server is listening on.
//
// Outputs: - Sends "MOVE q r" messages to the Manager server when it is this computer's turn.
//          - Displays a GUI window showing the live game board.
//          - Sends "RESET" or "EXIT" when the game ends (via dialog).

import java.io.BufferedReader;    // For reading text messages from the server socket
import java.io.IOException;       // For handling network and I/O errors
import java.io.InputStreamReader; // For converting the socket's byte stream to a character stream
import java.io.PrintWriter;       // For sending text messages to the server socket
import java.net.Socket;           // For establishing a TCP connection to the Manager server
import java.util.ArrayList;       // For building a dynamic list of empty cells on the board
import java.util.Collections;     // For shuffling the list of empty cells to pick a random one
import java.util.List;            // Interface type for the list of empty cells
import javax.swing.JFrame;        // For creating the computer player's GUI window
import javax.swing.JOptionPane;   // For showing the end-game dialog (Reset/Exit)
import javax.swing.SwingUtilities; // For scheduling GUI updates on the Swing event dispatch thread

public class ComputerClient {

    // The size of the hex board (6x6 grid). Must match the Manager and other clients.
    private static final int BOARD_SIZE = 6;

    // Unique identifier for this computer client (e.g., "Client-1" or "Client-2").
    // Used to register with the Manager so it knows which player this client represents.
    private final String id;

    // The hostname of the Manager server to connect to (e.g., "localhost").
    private final String host;

    // The TCP port number the Manager server is listening on (e.g., 6000).
    private final int port;

    // The output writer for sending messages to the Manager server over the socket.
    // Marked volatile because it is written by the socket thread and read by the move thread.
    private volatile PrintWriter out;

    // The player number assigned by the Manager (1 or 2). 0 means not yet assigned.
    // Player 1 is Blue (connects left-to-right), Player 2 is Red (connects top-to-bottom).
    private volatile int localPlayer = 0;

    // Tracks which winner has already been shown in the end-game dialog to avoid
    // showing the same dialog multiple times when duplicate STATE messages arrive.
    private volatile int promptedWinner = 0;

    // The TCP socket connection to the Manager server. Stored so it can be closed on shutdown.
    private volatile Socket socket;

    // The JFrame window that displays this computer player's board view.
    private JFrame frame;

    // A local copy of the board state received from the server. Each cell is:
    //   0 = empty, 1 = Player 1's piece (Blue), 2 = Player 2's piece (Red).
    // Used by the computer to find empty cells when choosing a random move.
    // Marked volatile because it is updated by the socket reader thread and read by the move thread.
    private volatile int[][] localBoard = new int[BOARD_SIZE][BOARD_SIZE];

    // The player number whose turn it currently is (1 or 2), as reported by the server.
    private volatile int currentPlayer = 0;

    // The winner of the game (1 or 2), or 0 if the game is still in progress.
    private volatile int winner = 0;

    // The Hex panel (JPanel) that renders the hexagonal game board in the GUI window.
    // Passed null as the MoveListener because the computer generates moves automatically.
    private final Hex hexPanel;

    /**
     * Constructor: Creates a new ComputerClient with the given identifier, server host, and port.
     *
     * @param id   The unique identifier for this client (e.g., "Client-1").
     * @param host The hostname of the Manager server (e.g., "localhost").
     * @param port The TCP port the Manager server is listening on (e.g., 6000).
     */
    public ComputerClient(String id, String host, int port) {
        this.id = id;     // Store the client identifier for registration with the Manager
        this.host = host; // Store the server hostname for the socket connection
        this.port = port; // Store the server port number for the socket connection

        //  CODE FOR COMPUTER VS COMPUTER: Create the Hex panel with no MoveListener (null)
        // because the computer does not need mouse click handling — it generates moves automatically.
        this.hexPanel = new Hex(null);
    }

    /**
     * start: Launches the computer client by creating the GUI window and starting
     *        the socket communication thread.
     *
     * Inputs:  None (uses instance fields set in the constructor).
     * Outputs: Opens a GUI window and begins communicating with the Manager server.
     */
    public void start() {
        createUi(); // Create and display the GUI window on the Swing event dispatch thread

        // Start a new background thread for socket communication so the GUI remains responsive.
        // The thread is named "Socket-<id>" for easier debugging in thread dumps.
        Thread socketThread = new Thread(this::runSocketLoop, "Socket-" + id);
        socketThread.start(); // Begin the socket connection and message reading loop
    }

    /**
     * createUi: Creates the JFrame window for this computer player's board view.
     *           Must be called on the Swing event dispatch thread for thread safety.
     *
     * Inputs:  None (uses the hexPanel and id instance fields).
     * Outputs: Displays a 700x700 pixel window titled "Computer Player - <id>".
     */
    private void createUi() {
        // Schedule the GUI creation on the Swing event dispatch thread to avoid threading issues
        SwingUtilities.invokeLater(() -> {
            // CODE FOR COMPUTER VS COMPUTER: Window title indicates this is a Computer player
            frame = new JFrame("Computer Player - " + id); // Create window with descriptive title
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE); // Exit the program if window is closed
            frame.setSize(700, 700);  // Set the window size to 700x700 pixels
            frame.add(hexPanel);      // Add the hex board panel to the window
            frame.setVisible(true);   // Make the window visible on screen
        });
    }

    /**
     * runSocketLoop: Connects to the Manager server and continuously reads incoming messages.
     *                This method runs on a background thread and blocks while waiting for messages.
     *                When a message arrives, it delegates to handleServerMessage() for processing.
     *
     * Inputs:  None (uses host, port, and id instance fields).
     * Outputs: Sends the client id to the server upon connection. Processes all incoming messages.
     */
    private void runSocketLoop() {
        // Try-with-resources: automatically closes the socket, reader, and writer when done
        try (Socket socket = connectWithRetry();  // Attempt to connect to the server with retries
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream())); // Reader for incoming server messages
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true)) { // Writer for outgoing messages (auto-flush enabled)

            this.socket = socket; // Store the socket reference so it can be closed on shutdown
            this.out = writer;    // Store the writer reference so other methods can send messages
            writer.println(id);   // Send this client's identifier to the server for registration

            String incoming; // Variable to hold each incoming message line from the server
            // Read messages from the server one line at a time until the connection is closed
            while ((incoming = in.readLine()) != null) {
                handleServerMessage(incoming); // Process each message received from the server
            }
        } catch (IOException e) {
            // Log any socket errors (e.g., connection lost, server shutdown)
            System.out.println("[" + id + "] socket error: " + e.getMessage());
        }
    }

    /**
     * connectWithRetry: Attempts to connect to the Manager server, retrying up to 20 times
     *                   with a 150ms delay between attempts. This handles the case where the
     *                   server hasn't finished starting up yet when the client tries to connect.
     *
     * Inputs:  None (uses host and port instance fields).
     * Outputs: Returns a connected Socket object.
     * Throws:  IOException if all 20 connection attempts fail.
     */
    private Socket connectWithRetry() throws IOException {
        IOException lastError = null; // Stores the most recent connection error for re-throwing
        // Try to connect up to 20 times (total wait: up to 3 seconds)
        for (int i = 0; i < 20; i++) {
            try {
                return new Socket(host, port); // Attempt to open a TCP connection to the server
            } catch (IOException e) {
                lastError = e; // Store the error in case all retries fail
                try {
                    Thread.sleep(150); // Wait 150ms before retrying the connection
                } catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt(); // Restore the interrupt flag if interrupted
                    break; // Stop retrying if the thread was interrupted
                }
            }
        }
        // All retries failed — throw the last error so the caller knows the connection failed
        throw lastError != null ? lastError : new IOException("Unable to connect to server");
    }

    /**
     * handleServerMessage: Processes a single message received from the Manager server.
     *                      Messages are text-based and start with a keyword (ASSIGN, STATE,
     *                      SHUTDOWN, INFO, ERROR) that determines how they are handled.
     *
     * @param message The raw message string received from the server.
     *
     * Inputs:  A message string from the server.
     * Outputs: Updates local state (player number, board, winner), updates the GUI,
     *          and triggers automatic moves when it is this computer's turn.
     */
    private void handleServerMessage(String message) {
        // ASSIGN message: The server tells this client which player number it is (1 or 2)
        if (message.startsWith("ASSIGN ")) {
            localPlayer = Integer.parseInt(message.substring(7).trim()); // Parse the player number from the message
            System.out.println("[" + id + "] assigned as Computer Player " + localPlayer); // Log the assignment
            return; // Done processing this message
        }

        // STATE message: The server broadcasts the current game state (whose turn, winner, board)
        if (message.startsWith("STATE ")) {
            String payload = message.substring(6); // Remove the "STATE " prefix to get the data
            String[] parts = payload.split(" ", 3); // Split into 3 parts: currentPlayer, winner, boardCSV
            if (parts.length < 3) {
                return; // Malformed STATE message — ignore it
            }

            currentPlayer = Integer.parseInt(parts[0]); // Parse whose turn it is (1 or 2)
            winner = Integer.parseInt(parts[1]);         // Parse the winner (0 = no winner yet)
            localBoard = deserializeBoard(parts[2]);     // Parse the board CSV into a 2D array

            //  CODE FOR COMPUTER VS COMPUTER: Update the GUI to show the current board state.
            // We capture the values in final local variables because the lambda runs later on
            // the Swing thread and the volatile fields might change by then.
            final int cp = currentPlayer;  // Capture current player for the GUI update lambda
            final int w = winner;          // Capture winner for the GUI update lambda
            final int[][] b = localBoard;  // Capture board state for the GUI update lambda
            // Schedule the GUI update on the Swing event dispatch thread for thread safety
            SwingUtilities.invokeLater(() -> hexPanel.applyServerState(b, cp, w, localPlayer));

            // Check if the game is still in progress (no winner yet)
            if (winner == 0) {
                promptedWinner = 0; // Reset the prompted winner tracker since the game is ongoing

                //  CODE FOR COMPUTER VS COMPUTER: If it is this computer's turn and no winner,
                // automatically generate and send one random move after a short visual delay.
                if (currentPlayer == localPlayer) {
                    // Spawn a new thread to handle the delay and move sending so we don't block
                    // the socket reader thread (which needs to keep reading server messages).
                    new Thread(() -> {
                        try {
                            Thread.sleep(500); // Wait 500ms so the board visually updates before the move
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt(); // Restore interrupt flag if interrupted
                        }
                        makeOneComputerMove(); // Pick a random empty cell and send the move to the server
                    }, "ComputerMove-" + id).start(); // Name the thread for debugging purposes
                }
            } else if (promptedWinner != winner) {
                // A winner has been determined and we haven't shown the dialog for this winner yet
                promptedWinner = winner; // Record that we've handled this winner to avoid duplicate dialogs

                // CODE FOR COMPUTER VS COMPUTER: Only the winning computer shows the end-game dialog
                if (localPlayer == winner) {
                    showEndGameDialog(winner); // Show Reset/Exit dialog for the winning computer
                } else {
                    // The losing computer just logs and waits for the winner's decision
                    System.out.println("[" + id + "] waiting for winner to choose reset or exit.");
                }
            }
            return; // Done processing this STATE message
        }

        // SHUTDOWN message: The server is shutting down, close this client
        if (message.startsWith("SHUTDOWN")) {
            System.out.println("[" + id + "] server requested shutdown."); // Log the shutdown request
            closeClientUi(); // Close the GUI window
            closeSocket();   // Close the TCP socket connection
            return; // Done processing this message
        }

        // INFO message: Informational text from the server (e.g., "Both clients connected")
        if (message.startsWith("INFO ")) {
            System.out.println("[" + id + "] " + message.substring(5)); // Log the info message
            return; // Done processing this message
        }

        // ERROR message: Error text from the server (e.g., "Not your turn")
        if (message.startsWith("ERROR ")) {
            System.out.println("[" + id + "] " + message); // Log the error message
            return; // Done processing this message
        }

        // Unknown message type — log it for debugging
        System.out.println("[" + id + "] unknown message: " + message);
    }

    /**
     * makeOneComputerMove: Selects and sends ONE move to the Manager server using a
     *                      DFS-based strategy. The decision process is:
     *                        1. Play any immediately winning move.
     *                        2. Block any immediately winning move for the opponent.
     *                        3. Use DFS to score each candidate move by how far the resulting
     *                           chain reaches toward the goal edge, and pick the best.
     *
     * Inputs:  Uses localBoard (the current board state) and out (the server writer).
     * Outputs: Sends a "MOVE q r" message to the server. Logs the move type to the console.
     */
    private void makeOneComputerMove() {
        PrintWriter writer = out;
        if (writer == null || winner != 0) {
            return;
        }

        // Snapshot the board so the background thread works on a consistent view.
        int[][] board = localBoard;
        int opponent = (localPlayer == 1) ? 2 : 1;

        // Collect all empty cells.
        List<int[]> emptyCells = new ArrayList<>();
        for (int q = 0; q < BOARD_SIZE; q++) {
            for (int r = 0; r < BOARD_SIZE; r++) {
                if (board[q][r] == 0) {
                    emptyCells.add(new int[]{q, r});
                }
            }
        }

        if (emptyCells.isEmpty()) {
            return;
        }

        // 1. Play an immediately winning move if one exists.
        for (int[] cell : emptyCells) {
            // Simulate placing our piece in this cell and check if it creates a winning path.
            int[][] sim = simulateMove(board, cell[0], cell[1], localPlayer);
            if (checkWinOnBoard(sim, localPlayer)) {
                sendMove(writer, cell[0], cell[1], "winning");
                return;
            }
        }

        // 2. Block the opponent's immediately winning move.
        for (int[] cell : emptyCells) {
            // Simulate placing the opponent's piece in this cell and check if it creates a winning path.
            int[][] sim = simulateMove(board, cell[0], cell[1], opponent);
            if (checkWinOnBoard(sim, opponent)) {
                sendMove(writer, cell[0], cell[1], "blocking");
                return;
            }
        }

        // 3. DFS heuristic: score every candidate move and pick the best.
        //    Score = (our chain-progress after the move) * 2 − (opponent chain-progress after the move).
        //    Shuffle first so that ties are broken randomly rather than always favouring (0,0).
        Collections.shuffle(emptyCells);
        int bestScore = Integer.MIN_VALUE;
        int[] bestCell = emptyCells.get(0);

        for (int[] cell : emptyCells) {
            int[][] sim = simulateMove(board, cell[0], cell[1], localPlayer);
            int myProgress   = dfsChainScore(sim, localPlayer);
            int oppProgress  = dfsChainScore(sim, opponent);
            int score = myProgress * 2 - oppProgress;
            if (score > bestScore) {
                bestScore = score;
                bestCell  = cell;
            }
        }

        sendMove(writer, bestCell[0], bestCell[1], "DFS");
    }

    // -------------------------------------------------------------------------
    // DFS helper methods
    // -------------------------------------------------------------------------

    /** Sends a MOVE command and logs which strategy chose it. */
    private void sendMove(PrintWriter writer, int q, int r, String strategy) {
        writer.println("MOVE " + q + " " + r);
        System.out.println("[" + id + "] Computer " + strategy + " move: (" + q + ", " + r + ")");
    }

    /** Returns a copy of board with (q, r) set to player. */
    private int[][] simulateMove(int[][] board, int q, int r, int player) {
        int[][] copy = new int[BOARD_SIZE][BOARD_SIZE];
        for (int i = 0; i < BOARD_SIZE; i++) {
            System.arraycopy(board[i], 0, copy[i], 0, BOARD_SIZE);
        }
        copy[q][r] = player;
        return copy;
    }

    /**
     * checkWinOnBoard: Returns true if player has a winning path on board.
     *   Player 1 wins by connecting q=0 to q=BOARD_SIZE-1.
     *   Player 2 wins by connecting r=0 to r=BOARD_SIZE-1.
     */
    private boolean checkWinOnBoard(int[][] board, int player) {
        boolean[][] visited = new boolean[BOARD_SIZE][BOARD_SIZE];
        for (int i = 0; i < BOARD_SIZE; i++) {
            int q = (player == 1) ? 0 : i;
            int r = (player == 1) ? i : 0;
            if (board[q][r] == player && !visited[q][r]) {
                if (dfsWinCheck(board, q, r, player, visited)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** DFS that returns true when player's pieces reach the opposite goal edge. */
    private boolean dfsWinCheck(int[][] board, int q, int r, int player, boolean[][] visited) {
        visited[q][r] = true;
        if (player == 1 && q == BOARD_SIZE - 1) return true;
        if (player == 2 && r == BOARD_SIZE - 1) return true;
        int[][] dirs = {{1, 0}, {1, -1}, {0, -1}, {-1, 0}, {-1, 1}, {0, 1}};
        for (int[] d : dirs) {
            int nq = q + d[0], nr = r + d[1];
            if (nq >= 0 && nq < BOARD_SIZE && nr >= 0 && nr < BOARD_SIZE
                    && !visited[nq][nr] && board[nq][nr] == player) {
                if (dfsWinCheck(board, nq, nr, player, visited)) return true;
            }
        }
        return false;
    }

    /**
     * dfsChainScore: Measures how far player's chain has advanced on board.
     *   For player 1 the "progress" coordinate is q; for player 2 it is r.
     *   The score is the maximum progress coordinate reachable by DFS from any
     *   start-edge cell of that player.  Any isolated pieces not connected to the
     *   start edge are also counted so early-game moves are scored meaningfully.
     */
    private int dfsChainScore(int[][] board, int player) {
        boolean[][] visited = new boolean[BOARD_SIZE][BOARD_SIZE];
        int score = 0;

        // DFS from every start-edge cell that belongs to player.
        for (int i = 0; i < BOARD_SIZE; i++) {
            int q = (player == 1) ? 0 : i;
            int r = (player == 1) ? i : 0;
            if (board[q][r] == player && !visited[q][r]) {
                score = Math.max(score, dfsMaxCoord(board, q, r, player, visited));
            }
        }

        // Also account for isolated pieces not yet connected to the start edge.
        for (int q = 0; q < BOARD_SIZE; q++) {
            for (int r = 0; r < BOARD_SIZE; r++) {
                if (board[q][r] == player && !visited[q][r]) {
                    int coord = (player == 1) ? q : r;
                    score = Math.max(score, coord);
                }
            }
        }

        return score;
    }

    /**
     * dfsMaxCoord: DFS over connected player cells; returns the maximum goal-axis
     *              coordinate (q for player 1, r for player 2) found in this component.
     */
    private int dfsMaxCoord(int[][] board, int q, int r, int player, boolean[][] visited) {
        visited[q][r] = true;
        int best = (player == 1) ? q : r;
        int[][] dirs = {{1, 0}, {1, -1}, {0, -1}, {-1, 0}, {-1, 1}, {0, 1}};
        for (int[] d : dirs) {
            int nq = q + d[0], nr = r + d[1];
            if (nq >= 0 && nq < BOARD_SIZE && nr >= 0 && nr < BOARD_SIZE
                    && !visited[nq][nr] && board[nq][nr] == player) {
                best = Math.max(best, dfsMaxCoord(board, nq, nr, player, visited));
            }
        }
        return best;
    }

    /**
     * deserializeBoard: Converts a comma-separated string of cell values into a 2D integer array
     *                   representing the board state. The CSV format is produced by the Manager's
     *                   serializeBoard() method.
     *
     * @param csv A comma-separated string of BOARD_SIZE*BOARD_SIZE integers (e.g., "0,0,1,2,0,...").
     * @return    A 2D integer array [BOARD_SIZE][BOARD_SIZE] where each cell is 0 (empty),
     *            1 (Player 1), or 2 (Player 2).
     */
    private int[][] deserializeBoard(String csv) {
        int[][] board = new int[BOARD_SIZE][BOARD_SIZE]; // Create a new empty board array
        String[] tokens = csv.split(","); // Split the CSV string into individual cell value strings

        // Validate that the CSV has the correct number of values for the board size
        if (tokens.length != BOARD_SIZE * BOARD_SIZE) {
            return board; // Return an empty board if the data is malformed
        }

        int index = 0; // Index to track position in the flat token array
        for (int q = 0; q < BOARD_SIZE; q++) {     // Iterate over each column
            for (int r = 0; r < BOARD_SIZE; r++) { // Iterate over each row
                board[q][r] = Integer.parseInt(tokens[index++]); // Parse each cell value and advance the index
            }
        }

        return board; // Return the fully populated board array
    }

    /**
     * showEndGameDialog: Displays a dialog box when the game ends, allowing the winning
     *                    computer to choose to reset the board or exit the game.
     *                    Only called for the winning computer player.
     *
     * @param winner The player number who won the game (1 or 2).
     *
     * Inputs:  The winner's player number and the frame/out instance fields.
     * Outputs: Sends "RESET" or "EXIT" to the server based on the dialog choice.
     */
    private void showEndGameDialog(int winner) {
        // Schedule the dialog on the Swing event dispatch thread for thread safety
        SwingUtilities.invokeLater(() -> {
            Object[] options = {"Reset Board", "Exit"}; // The two choices in the dialog
            // Show a dialog with the game result and ask whether to reset or exit
            int choice = JOptionPane.showOptionDialog(
                frame,                                    // Parent window for the dialog
                "Computer Player " + winner + " wins! Play Again?", // Message text
                "Game Over - " + id,                      // Dialog title
                JOptionPane.YES_NO_OPTION,                // Option type (two buttons)
                JOptionPane.QUESTION_MESSAGE,             // Icon type (question mark)
                null,                                     // No custom icon
                options,                                  // Custom button labels
                options[0]                                // Default selected button (Reset)
            );

            PrintWriter writer = out; // Get a local reference to the output writer
            if (writer == null) {
                return; // If not connected, do nothing
            }

            // Send the appropriate command to the server based on the user's choice
            if (choice == JOptionPane.YES_OPTION) {
                writer.println("RESET"); // Tell the server to reset the board for a new game
            } else {
                writer.println("EXIT");  // Tell the server to end the game and shut down
                closeClientUi();         // Close this computer's GUI window
            }
        });
    }

    /**
     * closeClientUi: Closes and disposes of this computer player's GUI window.
     *                Called when the game ends or the server shuts down.
     *
     * Inputs:  Uses the frame instance field.
     * Outputs: Disposes the JFrame window, freeing its resources.
     */
    private void closeClientUi() {
        // Schedule the window disposal on the Swing event dispatch thread for thread safety
        SwingUtilities.invokeLater(() -> {
            if (frame != null) {
                frame.dispose(); // Close and release the window resources
            }
        });
    }

    /**
     * closeSocket: Closes the TCP socket connection to the Manager server.
     *              Called when the server requests a shutdown.
     *
     * Inputs:  Uses the socket instance field.
     * Outputs: Closes the socket, ending the network connection.
     */
    private void closeSocket() {
        Socket current = socket; // Get a local reference to avoid race conditions
        if (current != null) {
            try {
                current.close(); // Close the TCP socket connection
            } catch (IOException ignored) {
                // Ignore errors when closing — the socket may already be closed
            }
        }
    }
}
