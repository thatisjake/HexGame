//Author: Jacob Miller
import java.awt.Color;

//A class to represent a drawn hexigon
public class Hexagon 
{
    //A Hexagon is represented by the side length, aka radius.
    public float SideLength;
    
    public HexCoordinate hexCoordinate; //The axial coordinate of the hexagon on the board.
    //Color of the Hexagon.
    public Color color;

    //Create a Hexagon with the given side length, position, and color.
    public Hexagon(float sideLength, int q, int r, Color color)
    {
        //Setting member variables to the values passed in.
        this.SideLength = sideLength;
        this.hexCoordinate = new HexCoordinate(q, r);
        this.color = color;
    }
    
}
