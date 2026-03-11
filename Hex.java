
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.*;

public class Hex extends JPanel
{


    public int boardState[][];

    private Hexagon hexagons[][]; //Array to hold the hexagons to be displayed.
    
    float hexagonFillPercentage = 0.9f; //Percentage of the hexagon's area to fill (for visual spacing).
    final int BOARD_SIZE = 6; //Define the size of the board (6x6 for a hex grid).
    
    int currentPlayer = 1; //Track the current player (1 or 2).

    public Hex()
    {
        boardState = new int[BOARD_SIZE][BOARD_SIZE]; //Initialize the board state for a hex grid.
        hexagons = new Hexagon[BOARD_SIZE][BOARD_SIZE]; //Initialize the hexagon array to hold the hexagons for display.

        //Initialize the board state to 0 (empty).
        for (int i = 0; i < BOARD_SIZE; i++)
        {
            for (int j = 0; j < BOARD_SIZE; j++)
            {
                boardState[i][j] = 0; //0 represents an empty cell.
                hexagons[i][j] = new Hexagon(0 , i, j, Color.LIGHT_GRAY); //Create a hexagon for each cell in the board.
            }
        }

        this.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                // Get the x and y coordinates of the click
                int x = e.getX();
                int y = e.getY();

                for(int i = 0; i < BOARD_SIZE; i++)
                {
                    for(int j = 0; j < BOARD_SIZE; j++)
                    {
                        if(withinHexagon(hexagons[i][j], x, y))
                        {
                            System.out.println("Clicked on hexagon at (" + i + ", " + j + ")");
                            // Update the board state for the clicked hexagon
                            if(boardState[i][j] == 0) // Only allow placing on empty cells
                            {
                                boardState[i][j] = currentPlayer; // Set the cell to the current player's number
                                currentPlayer = 3 - currentPlayer; // Switch player (1 to 2, or 2 to 1)
                                repaint(); // Repaint the panel to reflect the changes
                            }
                            break; // Exit after handling the click
                        }
                    }
                }
                if(checkWin(currentPlayer == 1 ? 2 : 1)) // Check if the previous player has won after the move
                {
                    JOptionPane.showMessageDialog(null, "Player " + (currentPlayer == 1 ? 2 : 1) + " wins!"); // Show a dialog announcing the winner
                    // Reset the game
                    for (int i = 0; i < BOARD_SIZE; i++)
                    {
                        for (int j = 0; j < BOARD_SIZE; j++)
                        {
                            boardState[i][j] = 0; // Reset the board state to empty
                        }
                    }
                    currentPlayer = 1; // Reset to player 1
                    repaint(); // Repaint the panel to reflect the reset
                }
                System.out.println("Mouse pressed at coordinates: (" + x + ", " + y + ")");
            }
        });
    }

    
    public boolean checkWin(int player)
    {
        //A win for player 1 is to connect q=0 to q = BOARD_SIZE-1, and for player 2 is to connect r=0 to r=BOARD_SIZE-1.
        //This can be checked using a simple searching algorithm.

        for(int i = 0; i < BOARD_SIZE; i++) //Check the starting edge
        {
            if(player == 1 && boardState[0][i] == player)
            {
                boolean[][] visited = new boolean[BOARD_SIZE][BOARD_SIZE]; //Keep track of visited hexagons to avoid cycles.
                if(DFS(new HexCoordinate(0, i), player, visited)) //Start a DFS from the edge hexagon to see if we can reach the opposite edge.
                {
                    return true; //If we can reach the opposite edge, the player wins.
                }
            }
            else if(player == 2 && boardState[i][0] == player)
            {
                boolean[][] visited = new boolean[BOARD_SIZE][BOARD_SIZE]; //Keep track of visited hexagons to avoid cycles.
                if(DFS(new HexCoordinate(i, 0), player, visited)) //Start a DFS from the edge hexagon to see if we can reach the opposite edge.
                {
                    return true; //If we can reach the opposite edge, the player wins.
                }
            }
            
        }
        
        return false;
    }

    public boolean DFS(HexCoordinate start, int player, boolean[][] visited)
    {
        //A simple depth first search to check if there's a path from the start coordinate to the opposite side of the board for the given player.
        //This is used in the checkWin function to determine if a player has won.

        visited[start.q][start.r] = true; //Mark the starting hexagon as visited.

        if(player == 1 && start.q == BOARD_SIZE - 1) //If player 1 reaches the opposite edge, they win.
        {
            return true;
        }
        else if(player == 2 && start.r == BOARD_SIZE - 1) //If player 2 reaches the opposite edge, they win.
        {
            return true;
        }

        for(HexCoordinate neighbor : start.getNeighbors())
        {
            if(neighbor.q >= 0 && neighbor.q < BOARD_SIZE && neighbor.r >= 0 && neighbor.r < BOARD_SIZE) //Check if the neighbor is within the board bounds.
            {
                if(!visited[neighbor.q][neighbor.r] && boardState[neighbor.q][neighbor.r] == player) //Check if the neighbor is not visited and belongs to the player.
                {
                    if(DFS(neighbor, player, visited)) //Recursively perform DFS on the neighbor.
                    {
                        return true; //If a path is found, return true.
                    }
                }
            }
        }

        return false; //If no path is found, return false.
    }

    @Override
    protected void paintComponent(Graphics g)
     {
        super.paintComponent(g); 
        
        float hexSize = getHexagonSize(g); //Calculate the appropriate hexagon size based on the panel dimensions.

        for(int q = 0; q < BOARD_SIZE; q++)
        {
            for(int r = 0; r < BOARD_SIZE; r++)
            {
                hexagons[q][r].color = boardState[q][r] == 0 ? Color.LIGHT_GRAY : (boardState[q][r] == 1 ? Color.BLUE : Color.RED); //Set the color of the hexagon based on the board state (0 = empty, 1 = player 1, 2 = player 2).
                hexagons[q][r].SideLength = hexSize; //Update the side length of each hexagon.
                hexagons[q][r].hexCoordinate.setScale(hexSize); //Update the spacing for each hexagon based on the new size.

                DisplayHexagon(g, hexagons[q][r]);
            }
        }
    }

    private float getHexagonSize(Graphics g)
    {
        float panelWidth = (float) getWidth(); //Get the width of the panel to calculate hexagon sizes and positions.
        float panelHeight = (float) getHeight(); //Get the height of the panel to calculate hexagon sizes and positions.

        if (panelWidth <= 0 || panelHeight <= 0)
        {
            return 0;
        }

        float boardSize = (float) BOARD_SIZE;

        // Pointy-top axial board extents (q,r from 0..BOARD_SIZE-1), including full-hex edge padding.
        // width  = sqrt(3) * s * (1.5 * BOARD_SIZE - 0.5)
        // height = s * (1.5 * BOARD_SIZE + 0.5)
        float widthFactor = (float) (Math.sqrt(3) * (1.5f * boardSize - 0.5f));
        float heightFactor = 1.5f * boardSize + 0.5f;

        float sizeFromWidth = panelWidth / widthFactor;
        float sizeFromHeight = panelHeight / heightFactor;

        return Math.min(sizeFromWidth, sizeFromHeight);
    }

    //A pointy topped hexagon drawn based on its center position and side length.
    private void DisplayHexagon(Graphics g, Hexagon hex)
    {
        g.setColor(hex.color); //Set the color for the hexagon.
        //Calculate the vertices of the hexagon based on its center and side length.
        int[] xPoints = new int[6];
        int[] yPoints = new int[6];
        
        for (int i = 0; i < 6; i++) 
        {
            xPoints[i] = (int) (hex.hexCoordinate.getX() + hex.SideLength * hexagonFillPercentage * Math.cos((i + 0.5f) * Math.PI / 3));
            yPoints[i] = (int) (hex.hexCoordinate.getY() + hex.SideLength * hexagonFillPercentage* Math.sin((i + 0.5f) * Math.PI / 3));
        }
        g.fillPolygon(xPoints, yPoints, 6); //Draw the filled hexagon.
    }
    
    private boolean withinHexagon(Hexagon hex, int x, int y)
    {
        //Calculate the distance from the center of the hexagon to the click point.
        float dx = x - hex.hexCoordinate.getX();
        float dy = y - hex.hexCoordinate.getY();
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        
        //Check if the distance is less than or equal to the radius of the circumscribed circle of the hexagon.
        return distance <= hex.SideLength * hexagonFillPercentage; //Using the fill percentage to allow for some spacing between hexagons.
    }
    
    public static void main(String[] args)
    {

        // Create a JFrame (the window)
        JFrame frame = new JFrame("Hex");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(600, 600); // Set the size of the window
        frame.add(new Hex()); // Add the custom JPanel
        frame.setVisible(true); // Display the window
    }
}