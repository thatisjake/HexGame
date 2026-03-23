import java.io.*;
import java.net.*;
import java.util.Random;

/**
 * ============================================================
 * CLASS: Player (Child Process)
 * ------------------------------------------------------------
 * PURPOSE:
 * Simulates a player in the Hex game.
 * This class represents a child process that communicates
 * with the parent (Manager) using sockets.
 *
 * FUNCTIONALITY:
 * - Waits for "TURN" message from Manager
 * - Generates a move (row, col)
 * - Sends move back to Manager
 * - Terminates cleanly when instructed
 *
 * INPUT:
 * - Port number (from command line)
 * - Messages from Manager ("TURN", "END", "RESET")
 *
 * OUTPUT:
 * - Sends moves (row,col) to Manager
 * - Prints logs for debugging/visual confirmation
 *
 * NOTE:
 * This class satisfies the "child process" requirement
 * in the assignment.
 * ============================================================
 */
public class Player {

    /**
     * MAIN FUNCTION
     * ------------------------------------------------------------
     * INPUT: Command line argument (port number)
     * OUTPUT: Communicates moves to Manager
     */
    public static void main(String[] args) {

        try {

            // Read port number from arguments
            int port = Integer.parseInt(args[0]);

            // Connect to Manager (parent process)
            Socket socket = new Socket("localhost", port);

            // Input stream to receive messages from Manager
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream())
            );

            // Output stream to send moves to Manager
            PrintWriter out = new PrintWriter(
                    socket.getOutputStream(), true
            );

            // Random generator for moves
            Random rand = new Random();

            // Control variable for loop execution
            boolean running = true;

            /**
             * MAIN LOOP (Child Process Execution)
             */
            while (running) {

                // Wait for message from Manager
                String msg = in.readLine();

                // If connection closed, exit loop
                if (msg == null) break;

                /**
                 * TURN MESSAGE:
                 * Manager requests a move
                 */
                if (msg.equals("TURN")) {

                    // Generate random move within board range
                    int x = rand.nextInt(6);
                    int y = rand.nextInt(6);

                    // Print move (for debugging / grading visibility)
                    System.out.println("Player (" + port + ") move: " + x + "," + y);

                    // Send move back to Manager
                    out.println(x + "," + y);
                }

                /**
                 * RESET MESSAGE:
                 * Game restarting
                 */
                else if (msg.equals("RESET")) {
                    System.out.println("Player (" + port + ") resetting for new game...");
                    // No internal state to reset in this simple version
                }

                /**
                 * END MESSAGE:
                 * Manager signals termination
                 */
                else if (msg.equals("END")) {

                    System.out.println("Player (" + port + ") terminating...");
                    running = false; // stop loop
                }
            }

            /**
             * CLEANUP (Child Process Shutdown)
             */
            socket.close();
            System.out.println("Player (" + port + ") stopped.");

        } catch (Exception e) {

            /**
             * Error handling
             */
            System.out.println("Player encountered an error.");
            e.printStackTrace();
        }
    }
}
