import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public class Client {
	private static final int BOARD_SIZE = 6;

	private final String id;
	private final String host;
	private final int port;

	private volatile PrintWriter out;
	private volatile int localPlayer = 0;
	private volatile int promptedWinner = 0;
	private volatile Socket socket;
	private JFrame frame;

	private final Hex hexPanel;

	public Client(String id, String host, int port) {
		this.id = id;
		this.host = host;
		this.port = port;
		this.hexPanel = new Hex(this::sendMove);
	}

	public void start() {
		createUi();

		Thread socketThread = new Thread(this::runSocketLoop, "Socket-" + id);
		socketThread.start();
	}

	private void createUi() {
		SwingUtilities.invokeLater(() -> {
			frame = new JFrame("Hex Client - " + id);
			frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
			frame.setSize(700, 700);
			frame.add(hexPanel);
			frame.setVisible(true);
		});
	}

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

		if (message.startsWith("SHUTDOWN")) {
			System.out.println("[" + id + "] server requested shutdown.");
			closeClientUi();
			closeSocket();
			return;
		}

		if (message.startsWith("INFO ")) {
			System.out.println("[" + id + "] " + message.substring(5));
			return;
		}

		if (message.startsWith("ERROR ")) {
			System.out.println("[" + id + "] " + message);
			return;
		}

		System.out.println("[" + id + "] unknown message: " + message);
	}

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

	private void sendMove(int q, int r) {
		PrintWriter writer = out;
		if (writer == null) {
			return;
		}
		writer.println("MOVE " + q + " " + r);
	}

	private void showEndGameDialog(int winner) {
		SwingUtilities.invokeLater(() -> {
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

	private void closeClientUi() {
		SwingUtilities.invokeLater(() -> {
			if (frame != null) {
				frame.dispose();
			}
		});
	}

	private void closeSocket() {
		Socket current = socket;
		if (current != null) {
			try {
				current.close();
			} catch (IOException ignored) {
			}
		}
	}

	public static void main(String[] args) {
		String id = args.length > 0 ? args[0] : "Client-1";
		String host = args.length > 1 ? args[1] : "localhost";
		int port = args.length > 2 ? Integer.parseInt(args[2]) : 5000;

		new Client(id, host, port).start();
	}
}
