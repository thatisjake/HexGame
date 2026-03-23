import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

/**
 * ============================================================
 * CLASS: Hex (Child Process View)
 * ------------------------------------------------------------
 * PURPOSE:
 * Displays a Hex board and handles user clicks.
 *
 * INPUT: Board state (2D array)
 * OUTPUT: Visual hex grid + click coordinates
 * ============================================================
 */
public class Hex extends JPanel {

    // Board data
    int[][] board;

    // Board size
    int size = 6;

    // Stores last clicked position
    public static int clickedRow = -1;
    public static int clickedCol = -1;

    /**
     * Constructor
     */
    public Hex(int[][] board) {
        this.board = board;

        /**
         * Mouse click listener for human moves
         */
        addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {

                int mx = e.getX();
                int my = e.getY();

                int r = Math.min(getWidth(), getHeight()) / 15;
                int startX = getWidth() / 4;
                int startY = getHeight() / 4;

                // Detect which hex was clicked
                for (int i = 0; i < size; i++) {
                    for (int j = 0; j < size; j++) {

                        int x = startX + j * (2 * r) + i * r;
                        int y = startY + i * (int)(1.7 * r);

                        if (Math.abs(mx - x) < r && Math.abs(my - y) < r) {
                            clickedRow = i;
                            clickedCol = j;
                        }
                    }
                }
            }
        });
    }

    /**
     * Draw the board
     */
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        int panelWidth = getWidth();
        int panelHeight = getHeight();

        int r = Math.min(panelWidth, panelHeight) / 15;

        int startX = panelWidth / 4;
        int startY = panelHeight / 4;

        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {

                int x = startX + j * (2 * r) + i * r;
                int y = startY + i * (int)(1.7 * r);

                // Set color based on player
                if (board[i][j] == 1)
                    g.setColor(Color.BLUE);
                else if (board[i][j] == 2)
                    g.setColor(Color.RED);
                else
                    g.setColor(Color.LIGHT_GRAY);

                drawHex(g, x, y, r);
            }
        }
    }

    /**
     * Draw a single hexagon
     */
    void drawHex(Graphics g, int x, int y, int r) {

        int[] xs = new int[6];
        int[] ys = new int[6];

        for (int i = 0; i < 6; i++) {
            xs[i] = (int)(x + r * Math.cos(Math.PI / 3 * i));
            ys[i] = (int)(y + r * Math.sin(Math.PI / 3 * i));
        }

        g.fillPolygon(xs, ys, 6);
        g.setColor(Color.BLACK);
        g.drawPolygon(xs, ys, 6);
    }
}
