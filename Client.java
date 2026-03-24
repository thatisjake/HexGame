//Author: Jacob Miller
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

// Networked human-player client for Hex. This class owns the UI window,
// maintains the socket connection to the Manager, and relays moves between
// the Hex panel and the server.
public class Client {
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

	// The last winner that was prompted with the end game dialog. Used to ensure only one prompt per game end.
	private volatile int promptedWinner = 0;

	// The socket connection to the Manager server. Marked volatile because it is accessed by multiple threads.
	private volatile Socket socket;

	// The main JFrame for the client's UI. Marked volatile because it is accessed by multiple threads (socket thread and EDT).
	private JFrame frame;

	// The Hex panel that displays the game board and handles user interaction. This is the main UI component of the client.
	private final Hex hexPanel;

	// Constructor for the Client class. Initializes the client with the given ID, host, and port, and creates the Hex panel for the UI.
	public Client(String id, String host, int port) {
		this.id = id;
		this.host = host;
		this.port = port;
		this.hexPanel = new Hex(this::sendMove);
	}

	// Starts the client by creating the UI and starting the socket communication thread.
	public void start() {
		createUi();

		// Start the socket communication in a separate thread to avoid blocking the UI. The thread will run the runSocketLoop method which handles all communication with the Manager server.
		Thread socketThread = new Thread(this::runSocketLoop, "Socket-" + id);
		socketThread.start();
	}
	
	// Creates the client UI on the Event Dispatch Thread. Initializes the JFrame and adds the Hex panel to it.
	private void createUi() {
		SwingUtilities.invokeLater(() -> {
			frame = new JFrame("Hex Client - " + id);
			frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
			frame.setSize(700, 700);
			frame.add(hexPanel);
			frame.setVisible(true);
		});
	}

	// Connects to the Manager and continuously processes line-based messages
	// until the server closes the connection or a socket error occurs.
	private void runSocketLoop() {
		try (Socket socket = connectWithRetry();
			 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
			 PrintWriter writer = new PrintWriter(socket.getOutputStream(), true)) {

			this.socket = socket;
			this.out = writer;
			writer.println(id);

			String incoming;
			while ((incoming = in.readLine()) != null) {
				handleServerMessage(incoming);
			}
		} catch (IOException e) {
			System.out.println("[" + id + "] socket error: " + e.getMessage());
		}
	}

	// Retries the initial socket connection for a short period so the client can
	// be started before the Manager has fully finished opening its server socket.
	private Socket connectWithRetry() throws IOException {
		IOException lastError = null;
		for (int i = 0; i < 20; i++) {
			try {
				return new Socket(host, port);
			} catch (IOException e) {
				lastError = e;
				try {
					Thread.sleep(150);
				} catch (InterruptedException interruptedException) {
					Thread.currentThread().interrupt();
					break;
				}
			}
		}

		throw lastError != null ? lastError : new IOException("Unable to connect to server");
	}

	// Handles the small text protocol used by the Manager.
	// ASSIGN gives this client its player number.
	// STATE pushes the full board state and game status.
	// SHUTDOWN, INFO, and ERROR are administrative messages.
	private void handleServerMessage(String message) {
		if (message.startsWith("ASSIGN ")) {
			localPlayer = Integer.parseInt(message.substring(7).trim());
			System.out.println("[" + id + "] assigned as Player " + localPlayer);
			return;
		}

		if (message.startsWith("STATE ")) {
			String payload = message.substring(6);
			String[] parts = payload.split(" ", 3);
			if (parts.length < 3) {
				return;
			}

			int currentPlayer = Integer.parseInt(parts[0]);
			int winner = Integer.parseInt(parts[1]);
			int[][] board = deserializeBoard(parts[2]);

			SwingUtilities.invokeLater(() -> hexPanel.applyServerState(board, currentPlayer, winner, localPlayer));

			if (winner == 0) {
				promptedWinner = 0;
			} else if (promptedWinner != winner) {
				promptedWinner = winner;
				if (localPlayer == winner) {
					showEndGameDialog(winner);
				} else {
					System.out.println("[" + id + "] waiting for winner to choose reset or exit.");
				}
			}
			return;
		}

		// Handle administrative messages from the server. SHUTDOWN means the server is closing and the client should clean up and exit. INFO and ERROR are just printed to the console for debugging purposes.
		if (message.startsWith("SHUTDOWN")) {
			System.out.println("[" + id + "] server requested shutdown.");
			closeClientUi();
			closeSocket();
			return;
		}
		// The INFO messages are sent by the Manager to provide informational updates to the clients, such as move confirmations or other game events. These messages are prefixed with "INFO " and the client simply prints the content of the message to the console for the user to see.
		if (message.startsWith("INFO ")) {
			System.out.println("[" + id + "] " + message.substring(5));
			return;
		}

		// The Manager may send ERROR messages if the client sends an invalid move or if there's some other issue.
		if (message.startsWith("ERROR ")) {
			System.out.println("[" + id + "] " + message);
			return;
		}

		System.out.println("[" + id + "] unknown message: " + message);
	}

	// Converts the board payload from the server into a BOARD_SIZE x BOARD_SIZE array.
	// The Manager sends cells in q-major order as a comma-separated list.
	private int[][] deserializeBoard(String csv) {
		int[][] board = new int[BOARD_SIZE][BOARD_SIZE];
		String[] tokens = csv.split(",");

		if (tokens.length != BOARD_SIZE * BOARD_SIZE) {
			return board;
		}

		int index = 0;
		for (int q = 0; q < BOARD_SIZE; q++) {
			for (int r = 0; r < BOARD_SIZE; r++) {
				board[q][r] = Integer.parseInt(tokens[index++]);
			}
		}

		return board;
	}

	// Sends a move request to the Manager using the shared text protocol.
	private void sendMove(int q, int r) {
		PrintWriter writer = out;
		if (writer == null) {
			return;
		}
		writer.println("MOVE " + q + " " + r);
	}

	// Shows the end-of-game options to the winning player. The winner decides whether
	// the Manager should reset the board for another round or shut everything down.
	private void showEndGameDialog(int winner) {
		SwingUtilities.invokeLater(() -> {
			// Present the two game-management actions supported by the server.
			Object[] options = {"Reset Board", "Exit"};
			int choice = JOptionPane.showOptionDialog(
				frame,
				"Player " + winner + " wins. Play Again?",
				"Game Over - " + id,
				JOptionPane.YES_NO_OPTION,
				JOptionPane.QUESTION_MESSAGE,
				null,
				options,
				options[0]
			);

			PrintWriter writer = out;
			if (writer == null) {
				return;
			}

			if (choice == JOptionPane.YES_OPTION) {
				writer.println("RESET");
			} else {
				writer.println("EXIT");
				closeClientUi();
			}
		});
	}

	// Closes the client UI by disposing of the JFrame on the Event Dispatch Thread.
	private void closeClientUi() {
		SwingUtilities.invokeLater(() -> {
			if (frame != null) {
				frame.dispose();
			}
		});
	}

	// Closes the current socket connection if one is still open.
	private void closeSocket() {
		Socket current = socket;
		if (current != null) {
			try {
				current.close();
			} catch (IOException ignored) {
			}
		}
	}

	// Launches the client from the command line.
	// args[0] = client id, args[1] = host, args[2] = port.
	public static void main(String[] args) {
		String id = args.length > 0 ? args[0] : "Client-1";
		String host = args.length > 1 ? args[1] : "localhost";
		int port = args.length > 2 ? Integer.parseInt(args[2]) : 5000;

		new Client(id, host, port).start();
	}
}
