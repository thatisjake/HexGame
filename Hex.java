//Author: Jacob Miller


import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.*;

//Hex handles the display of the game, as well as some of the interaction.
public class Hex extends JPanel
{

    //Interface for handling move requests from the UI. The Client class will implement this interface to send moves to the server when the user clicks on a hexagon.
    public interface MoveListener {
        void onMoveRequested(int q, int r);
    }


    //Represents the current state of the board, where 0 = empty, 1 = player 1, 2 = player 2.
    public int boardState[][];

    //Holds the hexagons for display, which are updated based on the board state. Each hexagon has a color and position that corresponds to its location on the board.
    private Hexagon hexagons[][]; //Array to hold the hexagons to be displayed.
    
    
    float hexagonFillPercentage = 0.9f; //Percentage of the hexagon's area to fill (for visual spacing).
    final int BOARD_SIZE = 6; //Define the size of the board (6x6 for a hex grid).

    //Whose turn it is (1 or 2)
    private int currentPlayer = 1;

    //Who won the game (0 = no winner, 1 = player 1 wins, 2 = player 2 wins).
    private int winner = 0;

    //The local player's number (0 = spectator, 1 = player 1, 2 = player 2).
    private int localPlayer = 0;

    private MoveListener moveListener;

    public Hex()
    {
        this(null);
    }

    public Hex(MoveListener moveListener)
    {
        this.moveListener = moveListener;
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

        //Listen for mouse clicks to handle user interaction with the hexagons.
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
                            if(boardState[i][j] == 0 && moveListener != null && winner == 0) // Only allow placing on empty cells
                            {
                                moveListener.onMoveRequested(i, j);
                            }
                            break; // Exit after handling the click
                        }
                    }
                }
                System.out.println("Mouse pressed at coordinates: (" + x + ", " + y + ")");
            }
        });
    }

    //Setter for the move listener, allowing the Client class to set itself as the listener to handle move requests from the UI.
    public void setMoveListener(MoveListener moveListener) {
        this.moveListener = moveListener;
    }

    //Applies the state received from the server to the local board and updates the display. This is called by the Client class when it receives a new game state from the server.
    public void applyServerState(int[][] state, int currentPlayer, int winner, int localPlayer) {
        for (int i = 0; i < BOARD_SIZE; i++) {
            System.arraycopy(state[i], 0, boardState[i], 0, BOARD_SIZE);
        }
        this.currentPlayer = currentPlayer;
        this.winner = winner;
        this.localPlayer = localPlayer;
        repaint();
    }

    //Checks if the given player has won the game.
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

    //Depth first search to check for a winning path for the given player starting from the given coordinate.
    //Note, This is a helper for the checkWin function, making it separate from the ComputerClient's dfs for deciding moves. 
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

        g.setColor(Color.BLACK);
        String turnText = winner == 0 ? "Turn: Player " + currentPlayer : "Winner: Player " + winner;
        String youText = localPlayer == 0 ? "You: Spectator" : "You: Player " + localPlayer;
        g.drawString(turnText + " | " + youText, 10, 20);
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
        JFrame frame = new JFrame("Hex");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(600, 600);
        frame.add(new Hex());
        frame.setVisible(true);
    }
}