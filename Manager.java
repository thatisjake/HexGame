import javax.swing.*;

/**
 * ============================================================
 * CLASS: Manager (Parent Process)
 * ------------------------------------------------------------
 * PURPOSE:
 * Controls the entire Hex game. Acts as the parent process.
 * Handles:
 *  - Game initialization
 *  - Mode selection (Computer vs Computer / Computer vs Human)
 *  - Turn execution
 *  - Win detection
 *  - Restart / Termination logic
 *
 * INPUT: User selection (mode + clicks)
 * OUTPUT: Updated boards + winner display + process control
 * ============================================================
 */
public class Manager {

    // Board size (6x6 hex grid)
    static final int SIZE = 6;

    // Final combined board (tracks all moves)
    static int[][] board = new int[SIZE][SIZE];

    // Board showing only Player 1 (human or computer1)
    static int[][] humanBoard = new int[SIZE][SIZE];

    // Board showing only Player 2 (computer)
    static int[][] computerBoard = new int[SIZE][SIZE];

    // GUI panels for each board
    static Hex finalPanel;
    static Hex humanPanel;
    static Hex computerPanel;

    // Mode flag: true = human mode, false = computer vs computer
    static boolean humanMode = false;

    // Controls game execution (parent process control)
    static volatile boolean running = true;

    // Signals when game is finished
    static volatile boolean gameOver = false;

    public static void main(String[] args) {

        try {

            /**
             * Ask user to select mode
             */
            String[] options = {"Computer vs Computer", "Computer vs Human"};
            int choice = JOptionPane.showOptionDialog(
                    null, "Select Mode", "Hex Game",
                    JOptionPane.DEFAULT_OPTION,
                    JOptionPane.INFORMATION_MESSAGE,
                    null, options, options[0]
            );

            // Set mode based on user selection
            humanMode = (choice == 1);

            /**
             * Create GUI windows (Manager + Player Boards)
             */
            SwingUtilities.invokeAndWait(() -> {

                // Dynamic titles based on mode
                String humanTitle = humanMode ? "Human Board" : "Computer 1";
                String compTitle  = humanMode ? "Computer Board" : "Computer 2";

                // Final combined board (Manager)
                JFrame finalFrame = new JFrame("Manager");
                finalPanel = new Hex(board);
                finalFrame.add(finalPanel);

                // End Game button (manual termination)
                JButton endButton = new JButton("End Game");
                endButton.addActionListener(e -> {
                    running = false;
                    System.out.println("End button pressed.");
                    System.out.println("Stopping child processes...");
                    try { Thread.sleep(1000); } catch(Exception ex) {}
                    System.out.println("All child processes stopped.");
                    System.exit(0);
                });

                finalFrame.add(endButton, java.awt.BorderLayout.SOUTH);
                finalFrame.setBounds(0, 0, 700, 700);
                finalFrame.setVisible(true);

                // Player 1 board
                JFrame hFrame = new JFrame(humanTitle);
                humanPanel = new Hex(humanBoard);
                hFrame.add(humanPanel);
                hFrame.setBounds(720, 0, 500, 500);
                hFrame.setVisible(true);

                // Player 2 board
                JFrame cFrame = new JFrame(compTitle);
                computerPanel = new Hex(computerBoard);
                cFrame.add(computerPanel);
                cFrame.setBounds(720, 520, 500, 500);
                cFrame.setVisible(true);
            });

            // Initialize boards
            resetBoards();

            int currentPlayer = 1; // Player 1 starts

            /**
             * MAIN GAME LOOP (Parent controlling children)
             */
            while (running) {

                int x = -1, y = -1;

                // HUMAN MOVE (only if human mode and player 1)
                if (humanMode && currentPlayer == 1) {

                    // Wait until user clicks
                    while (Hex.clickedRow == -1) {
                        Thread.sleep(100);
                    }

                    x = Hex.clickedRow;
                    y = Hex.clickedCol;

                    // Reset click
                    Hex.clickedRow = -1;
                    Hex.clickedCol = -1;

                } else {
                    // COMPUTER MOVE (random empty cell)
                    do {
                        x = (int)(Math.random() * SIZE);
                        y = (int)(Math.random() * SIZE);
                    } while (board[x][y] != 0);
                }

                // Apply move to main board
                board[x][y] = currentPlayer;

                // Update individual boards
                if (currentPlayer == 1)
                    humanBoard[x][y] = 1;
                else
                    computerBoard[x][y] = 2;

                // Refresh GUI
                SwingUtilities.invokeAndWait(() -> {
                    finalPanel.repaint();
                    humanPanel.repaint();
                    computerPanel.repaint();
                });

                System.out.println("Player " + currentPlayer + " move executed.");

                Thread.sleep(700); // delay for visibility

                /**
                 * CHECK WIN CONDITION
                 */
                if (checkWin(currentPlayer)) {

                    gameOver = true;

                    int choice2 = JOptionPane.showOptionDialog(
                            null,
                            "Player " + currentPlayer + " Wins!",
                            "Game Over",
                            JOptionPane.YES_NO_OPTION,
                            JOptionPane.INFORMATION_MESSAGE,
                            null,
                            new String[]{"Play Again", "Exit"},
                            "Play Again"
                    );

                    if (choice2 == 0) {
                        // Reset game
                        resetBoards();
                        finalPanel.repaint();
                        humanPanel.repaint();
                        computerPanel.repaint();
                        currentPlayer = 1;
                        gameOver = false;
                        continue;
                    } else {
                        // Proper termination
                        running = false;
                        System.out.println("Stopping child processes...");
                        Thread.sleep(1000);
                        System.out.println("All child processes stopped.");
                        System.exit(0);
                    }
                }

                // Switch player
                currentPlayer = 3 - currentPlayer;
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Reset all boards to empty state
     */
    static void resetBoards() {
        for (int i = 0; i < SIZE; i++)
            for (int j = 0; j < SIZE; j++) {
                board[i][j] = 0;
                humanBoard[i][j] = 0;
                computerBoard[i][j] = 0;
            }
    }

    /**
     * Check if a player has won using DFS
     */
    static boolean checkWin(int player) {

        boolean[][] visited = new boolean[SIZE][SIZE];

        for (int i = 0; i < SIZE; i++) {

            if (player == 1 && board[0][i] == player)
                if (dfs(0, i, player, visited)) return true;

            if (player == 2 && board[i][0] == player)
                if (dfs(i, 0, player, visited)) return true;
        }

        return false;
    }

    /**
     * Depth First Search to find path
     */
    static boolean dfs(int x, int y, int player, boolean[][] visited) {

        if (player == 1 && x == SIZE - 1) return true;
        if (player == 2 && y == SIZE - 1) return true;

        visited[x][y] = true;

        int[][] dirs = {{1,0},{1,-1},{0,-1},{-1,0},{-1,1},{0,1}};

        for (int[] d : dirs) {
            int nx = x + d[0];
            int ny = y + d[1];

            if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE) {
                if (!visited[nx][ny] && board[nx][ny] == player) {
                    if (dfs(nx, ny, player, visited)) return true;
                }
            }
        }
        return false;
    }
}
