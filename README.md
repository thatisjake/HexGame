# HexGame - Manager/Client Architecture

**Author:** Yaswitha Mannava & Jacob Miller

## Overview
Hex is a two-player strategy board game played on a 6×6 hexagonal grid. Players take turns placing pieces on empty hexagons. Player 1 (Blue) wins by connecting the left edge to the right edge (column 0 to column 5). Player 2 (Red) wins by connecting the top edge to the bottom edge (row 0 to row 5). The game uses a client-server networking architecture where a Manager (server) coordinates two Clients (players) over TCP sockets.

## Game Modes
The program supports three game modes, selectable via a dialog box that appears before the game starts:

### 1. Human vs Human 
- Two human players each control a Client window.
- Each player makes **1 move per turn** by clicking on an empty hexagon.
- Players alternate turns after each move.
- Two windows are displayed: Client-1 (Player 1) and Client-2 (Player 2).

### 2. Computer vs Computer 
- Two computer players automatically generate random moves.
- Each computer makes **1 move per turn**, then the turn switches to the other computer.
- 3 windows are displayed:
  - **Computer Player - Client-1**: Computer 1's board view (Player 1, Blue).
  - **Computer Player - Client-2**: Computer 2's board view (Player 2, Red).
  - **Manager - Game Observer**: The Manager's spectator board view.
- The computers send one move at a time, wait for the server to confirm the board state, then the other computer takes its turn. This ensures moves are always valid and the board is visually updated between each move.

### 3. Computer vs Human 
- Player 1 is a computer that automatically generates random moves.
- Player 2 is a human who clicks to place pieces.
- Each player makes **1 move per turn**, alternating just like Human vs Human.
- Three windows are displayed:
  - **Computer Player - Client-1**: Computer's board view (Player 1, Blue).
  - **Hex Client - Client-2**: Human player's board view (Player 2, Red).
  - **Manager - Game Observer**: The Manager's spectator board view.

## Architecture

### Files and Classes

| File | Class | Description |
|------|-------|-------------|
| `Manager.java` | `Manager` | The server. Listens for client connections, validates moves, enforces turn order, checks for wins using DFS, and broadcasts game state to all clients. Contains the `ClientHandler` inner class for handling each client's socket connection. Also displays the mode selection dialog and (in computer/hybrid modes) its own spectator board window. |
| `Client.java` | `Client` | The human player client. Connects to the Manager via TCP socket, displays a Hex board GUI, and sends moves when the user clicks on empty hexagons. Handles game-over dialogs (Reset/Exit). 
| `ComputerClient.java` | `ComputerClient` | The computer player client (NEW). Connects to the Manager just like a human Client, but automatically generates random moves instead of waiting for mouse clicks. Sends one move at a time and waits for the server's state update before the other player takes their turn. |
| `Hex.java` | `Hex` | The game board GUI panel (JPanel). Renders the hexagonal grid, colors pieces by player, displays turn/winner info, and handles mouse click detection on hexagons. 
| `Hexagon.java` | `Hexagon` | Data class representing a single hexagon with side length, axial coordinate, and color. 
| `HexCoordinate.java` | `HexCoordinate` | Axial coordinate system (q, r) for pointy-top hexagons. Provides neighbor calculation and pixel position conversion. 

### Network Protocol
Communication between Manager and Clients uses a simple text-based protocol over TCP:

| Message | Direction | Description |
|---------|-----------|-------------|
| `ASSIGN <playerNumber>` | Server → Client | Tells the client which player number they are (1 or 2). |
| `STATE <currentPlayer> <winner> <board_csv>` | Server → Client | Broadcasts the full game state: whose turn it is, winner (0 if none), and the board as a comma-separated list of cell values. |
| `MOVE <q> <r>` | Client → Server | A player requests to place a piece at column q, row r. |
| `RESET` | Client → Server | Request to reset the board and start a new game. |
| `EXIT` | Client → Server | Request to end the game and shut down. |
| `SHUTDOWN` | Server → Client | Tells clients the server is shutting down. |
| `INFO <message>` | Server → Client | Informational message (e.g., "Both clients connected"). |
| `ERROR <message>` | Server → Client | Error message (e.g., "Not your turn", "Cell is already occupied"). |

### How Turns Work
All three game modes use the same turn logic: **1 move per turn**. After each valid move, the current player switches to the other player. This is the same behavior as the original Human vs Human mode. The only difference between modes is whether the players are human (clicking) or computer (auto-generating random moves).

### How the Computer Makes Moves
The `ComputerClient` uses a state-driven approach:
1. When a `STATE` message arrives and it's the computer's turn, it spawns a thread that waits 500ms (for visual effect), then picks a random empty cell and sends a `MOVE`.
2. The server processes the move, switches the current player, and broadcasts a new `STATE`.
3. If it's the other player's turn now, the computer does nothing and waits.
4. When the other player finishes their move and the turn comes back, step 1 repeats.

This one-move-at-a-time approach ensures the computer always has the latest board state and avoids race conditions.

### Win Detection
The Manager uses Depth-First Search (DFS) to check for a win after each move:
- **Player 1 (Blue)**: Searches for a connected path from column 0 (left edge) to column 5 (right edge).
- **Player 2 (Red)**: Searches for a connected path from row 0 (top edge) to row 5 (bottom edge).
- Neighbors in the hex grid are the 6 adjacent cells in axial coordinates: East, Northeast, Northwest, West, Southwest, Southeast.

## Setup Instructions (Unzip, Compile, and Run)

### Prerequisites
- **Java JDK 8 or higher** must be installed on your machine.
- To check if Java is installed, open a terminal (or Command Prompt on Windows) and type:
  ```bash
  java -version
  javac -version
  ```
  Both commands should show a version number. If not, download and install the JDK from [https://www.oracle.com/java/technologies/downloads/](https://www.oracle.com/java/technologies/downloads/) or use OpenJDK.

### Step 1: Unzip the Project
1. Download the `.zip` file to your computer.
2. Unzip it:
   - **Windows**: Right-click the `.zip` file → "Extract All..." → Choose a destination folder → Click "Extract".
   - **macOS**: Double-click the `.zip` file. It will automatically extract to a folder in the same location.
   - **Linux**: Open a terminal and run:
     ```bash
     unzip HexGame-Manager-Client.zip
     ```

### Step 2: Open a Terminal in the Project Folder
1. Open a terminal (Terminal on macOS/Linux, Command Prompt or PowerShell on Windows).
2. Navigate to the unzipped project folder:
   ```bash
   cd path/to/HexGame-Manager-Client
   ```
   Replace `path/to/` with the actual path where you unzipped the files. For example:
   - **Windows**: `cd C:\Users\YourName\Downloads\HexGame-Manager-Client`
   - **macOS**: `cd /Users/YourName/Downloads/HexGame-Manager-Client`
   - **Linux**: `cd /home/YourName/Downloads/HexGame-Manager-Client`

### Step 3: Compile
Run the following command to compile all Java source files:
```bash
javac HexCoordinate.java Hexagon.java Hex.java Client.java ComputerClient.java Manager.java
```
This will create `.class` files in the same directory. If you see no errors, compilation was successful.

### Step 4: Run
```bash
java Manager
```

A dialog box will appear asking you to select a game mode:
- **Human vs Human**: Two clickable game boards open.
- **Computer vs Computer**: Three boards open (two computer players + manager observer). The computers play automatically.
- **Computer vs Human**: Three boards open (one computer + one human + manager observer). The computer plays automatically; the human clicks to make moves.

### Run with Custom Port
```bash
java Manager 7000
```

### Run Server Only (for remote clients)
```bash
java Manager 6000 server-only
```

## Assumptions
- The original Human vs Human mode is not modified in any way. All existing code in `Client.java`, `Hex.java`, `HexCoordinate.java`, and `Hexagon.java` remains unchanged.
- All three game modes use **1 move per turn** (each player places one piece, then the turn switches to the other player). This is the same turn logic as the original Human vs Human mode.
- In Computer vs Computer and Computer vs Human modes, the computer player uses **random move selection** — it picks a random empty cell each turn. There is no AI strategy or intelligence behind the computer's moves.
- In Computer vs Human mode, the **computer is always Player 1** (Blue, goes first) and the **human is always Player 2** (Red, goes second). There is no option to swap which player the human controls.
- The Manager's spectator window (shown in Computer vs Computer and Computer vs Human modes) is **view-only** — it displays the board but does not allow any interaction or move input.
- The mode selection dialog must be answered before the game starts. If the user closes the dialog without selecting a mode, the program exits.
- The game runs entirely on **localhost** (single machine). All three windows (or two, in Human vs Human mode) open on the same computer. The server and clients communicate over TCP port 6000 by default.
- The computer player waits **500 milliseconds** between moves for visual effect, so the human observer can see each move being placed on the board.

## Known Limitations
- The computer player uses purely random move selection (no strategy or AI).
- In Computer vs Human mode, the computer (Player 1) always goes first. The human must wait for the computer to make its move before clicking.
- The game board is fixed at 6×6. Changing `BOARD_SIZE` requires updating it in multiple files.

## New Code Identification
All new code added for the Computer vs Computer and Computer vs Human modes is marked with comments:
- `// CODE FOR COMPUTER VS COMPUTER:` — Code added for the computer vs computer mode.
- `// CODE FOR COMPUTER VS HUMAN:` — Code added for the computer vs human mode.

These comments explain what each new section of code does.
