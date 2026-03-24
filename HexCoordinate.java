//Author: Jacob Miller

//Pointy top hexagon coordinate class using axial coordinates (q, r).
public class HexCoordinate{
    public int q; //Column coordinate
    public int r; //Row coordinate
    public float verticalSpacing;   //Vertical spacing between hexagons, calculated based on side length.
    public float horizontalSpacing; //Horizontal spacing between hexagons, calculated based on side length.
    

    //Constructor for a hex coordinate
    public HexCoordinate(int q, int r) {
        this.q = q;
        this.r = r;
    }


    //Gets the neighboring hex coordinates in the 6 axial directions.
    public HexCoordinate[] getNeighbors()
    {
        //Return the 6 neighboring hex coordinates in axial directions.
        return new HexCoordinate[] {
            new HexCoordinate(q + 1, r),     // East
            new HexCoordinate(q + 1, r - 1), // Northeast
            new HexCoordinate(q, r - 1),     // Northwest
            new HexCoordinate(q - 1, r),     // West
            new HexCoordinate(q - 1, r + 1), // Southwest
            new HexCoordinate(q, r + 1)      // Southeast
        };
    }

    //Sets the scale of the hexagons
    public void setScale(float sideLength)
    {
        horizontalSpacing = sideLength * (float) Math.sqrt(3); //Horizontal spacing is sqrt(3) times the side length.
        verticalSpacing = sideLength * 1.5f; //Vertical spacing is 1.5 times the side length.
    }

    public float getX()
    {
        //Every row starts a half hexagon to the right of the previous row, hence the r * (horizontalSpacing / 2) term.
        return q * horizontalSpacing + r * (horizontalSpacing / 2) + horizontalSpacing / 2; //Calculate x based on column and horizontal spacing.
    }
    public float getY()
    {
        return r * verticalSpacing + verticalSpacing / 2; //Calculate y based on row and vertical spacing.
    }


}