/*
 * Copyright (c) 2000-2003 by David Sullivan
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Library General Public
 * License (LGPL) as published by the Free Software Foundation.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Library General Public License for more details.
 *
 * You should have received a copy of the GNU Library General Public
 * License along with this library; if not, copies are available
 * at http://www.opensource.org.
 */
package VASL.LOS.Map;

import java.awt.Point;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;

import static java.lang.StrictMath.cos;

/**
 * Title:        Hex.java
 * Copyright:    Copyright (c) 2001 David Sullivan Zuericher Strasse 6 12205 Berlin Germany. All rights reserved.
 * @author       David Sullivan
 * @version      1.0+
 */
public class Hex {

	// Property variables
	private	String	name;
	private	int		columnNumber;
	private	int		rowNumber;
	private	int baseLevelofHex;
	private	boolean northOnMap		= true;
	private	boolean northEastOnMap  = true;
	private	boolean southEastOnMap  = true;
	private	boolean southOnMap		= true;
	private	boolean southWestOnMap  = true;
	private	boolean northWestOnMap  = true;

	// the parent map
	private final Map map;

	// geometric variables
	private	Point2D.Double   center;
	private	Polygon hexBorder 		= new Polygon(); // the hex border
	private	Polygon extendedHexBorder	= new Polygon(); // one pixel larger than the hex border
    private	Polygon hexOverlayBorder	= new Polygon(); // one pixel larger than the hex border
	// location variables (center and each hexside)
    // the point for each hexside location will be the midpoint of the hexside offset one pixel toward the center of the hex
	private	Location[] hexsideLocations = new Location[6];
	private	Location centerLocation;

	// terrain variables
	private Terrain[] hexsideTerrain  = new Terrain[6]; // hexside terrain is wall, hedge, etc.
	private	boolean[] hexsideHasCliff  = new boolean[6];

	// other stuff
    private Bridge	bridge;
    private	boolean stairway;

    private double hexWidth;
    private double hexHeight;
    private Point2D.Double centerDot;

    /**
     * Create a new hex
     * @param col the hex column - the first is 0
     * @param row the hex row - first is 0
     * @param name hex name
     * @param centerDot location of hex center dot on map
     * @param hexHeight hex height
     * @param hexWidth hex width
     * @param map the map
     * @param baseLevelofHex base elevation of hex
     * @param terrain default terrain used for all locations
     */
    public Hex(int col, int row, String name, Point2D.Double centerDot, double hexHeight, double hexWidth, Map map, int baseLevelofHex, Terrain terrain) {

		this.baseLevelofHex = baseLevelofHex;
		columnNumber = col;
		rowNumber	= row;
		this.map	= map;
        this.name = name;

		this.hexWidth=hexWidth;
        this.hexHeight=hexHeight;
        this.centerDot = centerDot;
        center = fixMapEdgePoints(centerDot.getX(), centerDot.getY());
        initHexNew(terrain);

	}

	/**
	 * Initialized the hex using custom geometry
	 */
	private void initHexNew(Terrain terr){

        final double x = centerDot.getX();
		final double y = centerDot.getY();

        // create the hex geometry. Hexes are assumed to be oriented with the top and bottom hexsides
        // parallel to the map top/bottom

        // the length of the a hexside equals the distance from the center point to the vertexes
        // final double hexside = hexHeight/(2.0*cos(Math.toRadians(30.0)));
        final double hexside = hexWidth*2.0/3.0;
        final double verticalOffset = hexHeight/2.0;

        // [0] is the left-most vertex on the top hexside and the other points are clockwise from there
        Point2D.Double[] vertexPoints = new Point2D.Double[6];
        vertexPoints[0] = fixMapEdgePoints(-hexside / 2.0 + x, -verticalOffset + y);
        vertexPoints[1] = fixMapEdgePoints(hexside / 2.0 + x, -verticalOffset + y);
        vertexPoints[2] = fixMapEdgePoints(hexside + x, y);
        vertexPoints[3] = fixMapEdgePoints(hexside / 2.0 + x, verticalOffset + y);
        vertexPoints[4] = fixMapEdgePoints(-hexside / 2.0 + x, verticalOffset + y);
        vertexPoints[5] = fixMapEdgePoints(-hexside + x, y);

        int extborder=1;
        if (hexWidth > 168 && hexHeight > 194) {extborder =2;}
        for (int i = 0; i < 6; i++) {

            // create the hex borders - extended being one pixel larger
            hexBorder.addPoint((int) Math.round(vertexPoints[i].x), (int) Math.round(vertexPoints[i].y));
            switch (i) {
                case 0:
                    extendedHexBorder.addPoint((int) vertexPoints[i].x - extborder, (int) vertexPoints[i].y - extborder);
                    break;
                case 1:
                    extendedHexBorder.addPoint((int) vertexPoints[i].x + extborder, (int) vertexPoints[i].y - extborder);
                    break;
                case 2:
                    extendedHexBorder.addPoint((int) vertexPoints[i].x + extborder, (int) vertexPoints[i].y);
                    break;
                case 3:
                    extendedHexBorder.addPoint((int) vertexPoints[i].x + extborder, (int) vertexPoints[i].y + extborder);
                    break;
                case 4:
                    extendedHexBorder.addPoint((int) vertexPoints[i].x - extborder, (int) vertexPoints[i].y + extborder);
                    break;
                case 5:
                    extendedHexBorder.addPoint((int) vertexPoints[i].x - extborder, (int) vertexPoints[i].y);
                    break;
            }

        }

        // the hexside point is the hexside center point translated one pixel toward the hex center point
        // [0] is the top hexside and the other points are clock-wise from there
        Point2D.Double[] hexsidePoints = new Point2D.Double[6];
        final double horizontalOffset = cos(Math.toRadians(30.0)) * verticalOffset;

        hexsidePoints[0] = fixMapEdgePoints((int) x,                           (int) (-verticalOffset + y + 1.0));
        hexsidePoints[1] = fixMapEdgePoints((int) (horizontalOffset + x - 1),  (int) (-verticalOffset/2.0 + y + 1.0));
        hexsidePoints[2] = fixMapEdgePoints((int) (horizontalOffset + x - 1),  (int) (verticalOffset/2.0 + y - 1.0));
        hexsidePoints[3] = fixMapEdgePoints((int) x,                           (int) (verticalOffset + y - 1.0));
        hexsidePoints[4] = fixMapEdgePoints((int) (-horizontalOffset + x + 1),  (int) (verticalOffset/2.0 + y - 1.0));
        hexsidePoints[5] = fixMapEdgePoints((int) (-horizontalOffset + x + 1),  (int) (-verticalOffset/2.0 + y + 1.0));

        setHexFlags();

        createLocations(terr, vertexPoints, hexsidePoints);
	}

    /**
     * Change name of Hex, CenterLocation and hexside locations when doing cropping/flipping
     * @param name new name for hex
     */
    public void resetHexAndLocationNames(String name){
        this.name = name;
        this.centerLocation.setName(name);
        resetHexsideLocationNames();
    }

    /**
     * Create the the set of "empty" hex locations - i.e they will not reflect the grid terrain
     * @param terr a default terrain used for all locations
     * @param vertexPoints the hex vertex points
     * @param hexsidePoints the hex hexside points
     */
    private void createLocations(Terrain terr, Point2D.Double[] vertexPoints, Point2D.Double[] hexsidePoints) {

        // create center and hexside locations
        centerLocation = new Location(
                name,
                baseLevelofHex,
                getHexCenter(),
                getHexCenter(),
                getHexCenter(),
                this,
                terr
        );

        hexsideLocations[0] = new Location(
                name + ":North",
                baseLevelofHex,
                new Point((int)vertexPoints[0].getX(),
                        (int)vertexPoints[0].getY()),
                new Point((int)vertexPoints[1].getX(),
                        (int)vertexPoints[1].getY()),
                new Point((int)hexsidePoints[0].getX(),
                        (int)hexsidePoints[0].getY()),
                this,
                terr
        );

        hexsideLocations[1] = new Location(
                name +  ":NorthEast",
                baseLevelofHex,
                new Point((int)vertexPoints[1].getX(),
                        (int)vertexPoints[1].getY()),
                new Point((int)vertexPoints[2].getX(),
                        (int)vertexPoints[2].getY()),
                new Point((int)hexsidePoints[1].getX(),
                        (int)hexsidePoints[1].getY()),
                this,
                terr
        );

        hexsideLocations[2] = new Location(
                name +  ":SouthEast",
                baseLevelofHex,
                new Point((int)vertexPoints[2].getX(),
                        (int)vertexPoints[2].getY()),
                new Point((int)vertexPoints[3].getX(),
                        (int)vertexPoints[3].getY()),
                new Point((int)hexsidePoints[2].getX(),
                        (int)hexsidePoints[2].getY()),
                this,
                terr
        );

        hexsideLocations[3] = new Location(
                name +  ":South",
                baseLevelofHex,
                new Point((int)vertexPoints[3].getX(),
                        (int)vertexPoints[3].getY()),
                new Point((int)vertexPoints[4].getX(),
                        (int)vertexPoints[4].getY()),
                new Point((int)hexsidePoints[3].getX(),
                        (int)hexsidePoints[3].getY()),
                this,
                terr
        );

        hexsideLocations[4] = new Location(
                name +  ":SouthWest",
                baseLevelofHex,
                new Point((int)vertexPoints[4].getX(),
                        (int)vertexPoints[4].getY()),
                new Point((int)vertexPoints[5].getX(),
                        (int)vertexPoints[5].getY()),
                new Point((int)hexsidePoints[4].getX(),
                        (int)hexsidePoints[4].getY()),
                this,
                terr
        );

        hexsideLocations[5] = new Location(
                name +  ":NorthWest",
                baseLevelofHex,
                new Point((int)vertexPoints[5].getX(),
                        (int)vertexPoints[5].getY()),
                new Point((int)vertexPoints[0].getX(),
                        (int)vertexPoints[0].getY()),
                new Point((int)hexsidePoints[5].getX(),
                        (int)hexsidePoints[5].getY()),
                this,
                terr
        );
    }

    /**
     * @param x the x coordinate of the point
     * @param y the y coordinate of the point
     * @return a point that has been adjusted so it is on the map if x or y are off the map by a pixel or two
     */
    private Point2D.Double fixMapEdgePoints(double x, double y) {

        double newX = x == -1.0 ? 0.0 : x;
        double newY = y == -1.0 ? 0.0 : y;
        newX = (int) newX == map.getGridWidth()  || (int) newX == (map.getGridWidth() + 1.0)  ? (map.getGridWidth()  - 1.0) : newX;
        newY = (int) newY == map.getGridHeight() || (int) newY == (map.getGridHeight() + 1.0) ? (map.getGridHeight() - 1.0) : newY;

        return new Point2D.Double(newX, newY);
    }

    /**
     * set the "on map?" flags
     */
    private void  setHexFlags() {
        // reworked Jan 2020 by Doug R to reflect hex configuration possibilities
        // first column?
        //ToDo fix this to work with new flipping and cropping
        // need different values for getMapConfiguration()
        if (map.getMapConfiguration().equals("Normal") && map.getA1CenterY()!=65) {
            if (columnNumber == 0) {
                southWestOnMap = false;
                northWestOnMap = false;
            }
            // last column?
            if (columnNumber + 1 == map.getWidth()) {
                southEastOnMap = false;
                northEastOnMap = false;
            }
            // first hex in odd column?
            if ((columnNumber % 2 == 1) && (rowNumber == 0)) {
                northOnMap = false;
                northEastOnMap = false;
                northWestOnMap = false;
            }
            // last hex in odd column?
            if ((columnNumber % 2 == 1) && (rowNumber == map.getHeight())) {
                southOnMap = false;
                southEastOnMap = false;
                southWestOnMap = false;
            }
        } else if (map.getMapConfiguration().equals("Toplefthalfheight")) {
            // first column
            if (columnNumber == 0) {
                southWestOnMap = false;
                northWestOnMap = false;
            }

            // last column?
            if (columnNumber + 1 == map.getWidth()) {
                southEastOnMap = false;
                northEastOnMap = false;
            }
            //first hex in even column (A, C, E as A = col 0)
            if ((columnNumber % 2 == 0) && (rowNumber == 0)) {
                northOnMap = false;
                northEastOnMap = false;
                northWestOnMap = false;
            }
            // last hex in even column?
            if ((columnNumber % 2 == 0) && (rowNumber == map.getHeight())) {
                southOnMap = false;
                southEastOnMap = false;
                southWestOnMap = false;
            }
        } else if (map.getMapConfiguration().equals("FullHex")) {
            // no need to do first and last col tests as all east/west hexides on map due to "Full" config
            // first hex in odd column?
            if ((columnNumber % 2 == 1) && (rowNumber == 0)) {
                northOnMap = false;
                northEastOnMap = false;
                northWestOnMap = false;
            }
            // last hex in odd column?
            if ((columnNumber % 2 == 1) && (rowNumber == map.getHeight())) {
                southOnMap = false;
                southEastOnMap = false;
                southWestOnMap = false;
            }
        } else if (map.getMapConfiguration().equals("FullHexhalfheight")) {
            // no need to do first and last col tests as all east/west hexides on map due to "Full" config
            //first hex in even column (A, C, E as A = col 0)
            if ((columnNumber % 2 == 0) && (rowNumber == 0)) {
                northOnMap = false;
                northEastOnMap = false;
                northWestOnMap = false;
            }
            // last hex in even column?
            if ((columnNumber % 2 == 0) && (rowNumber == map.getHeight())) {
                southOnMap = false;
                southEastOnMap = false;
                southWestOnMap = false;
            }
            //ToDo check this below
            // above works for geo style where one col (odd or even) has all full height hexes and the other column has a top and bottom half hex
            // need to deal with configuration where one col (odd or even) has top half height hex and bottom full height and the other column has top full height hex and bottom half height hex
            // at present RO is the only los-enabled map board with this configuration - see below
        } else if (map.getMapConfiguration().equals("ToplefthalfheightEqualRowCount") || map.getA1CenterY()==65) {
            // first column
            if (columnNumber == 0) {
                southWestOnMap = false;
                northWestOnMap = false;
            }
            // last column?
            if (columnNumber + 1 == map.getWidth()) {
                southEastOnMap = false;
                northEastOnMap = false;
            }
            //first hex in even column (A, C, E as A = col 0)
            if ((columnNumber % 2 == 0) && (rowNumber == 0)) {
                northOnMap = false;
                northEastOnMap = false;
                northWestOnMap = false;
            }
            // last hex in odd column?
            if ((columnNumber % 2 == 1) && (rowNumber + 1 == map.getHeight())) {
                southOnMap = false;
                southEastOnMap = false;
                southWestOnMap = false;
            }
        } else if (map.getMapConfiguration().equals("FullHexEqualRowCount")) {
            // no need to do first and last col tests as all east/west hexides on map due to "Full" config
            // first hex in odd column ?
            if ((columnNumber % 2 == 1) && (rowNumber == 0)) {
                northOnMap = false;
                northEastOnMap = false;
                northWestOnMap = false;
            }
            // last hex in even column?
            if ((columnNumber % 2 == 0) && (rowNumber == map.getHeight() - 1)) {
                southOnMap = false;
                southEastOnMap = false;
                southWestOnMap = false;
            }
        }
    }

	// used to update the hexside location once the map has been fully initialized and in new crop/flip methods
	public void resetHexsideLocationNames(){

		if (map.getAdjacentHex(this, 0) != null) {
            hexsideLocations[0].setName(name + "/" + map.getAdjacentHex(this, 0).getName());
        }
        else {
            hexsideLocations[0].setName("");
        }
		if (map.getAdjacentHex(this, 1) != null) {
            hexsideLocations[1].setName(name + "/" + map.getAdjacentHex(this, 1).getName());
        }
        else {
            hexsideLocations[1].setName("");
        }
		if (map.getAdjacentHex(this, 2) != null) {
            hexsideLocations[2].setName(name + "/" + map.getAdjacentHex(this, 2).getName());
        }
        else {
            hexsideLocations[2].setName("");
        }
		if (map.getAdjacentHex(this, 3) != null) {
            hexsideLocations[3].setName(name + "/" + map.getAdjacentHex(this, 3).getName());
        } else {
            hexsideLocations[3].setName("");
        }
		if (map.getAdjacentHex(this, 4) != null) {
            hexsideLocations[4].setName(name + "/" + map.getAdjacentHex(this, 4).getName());
        }
        else {
            hexsideLocations[5].setName("");
        }
		if (map.getAdjacentHex(this, 5) != null) {
            hexsideLocations[5].setName(name + "/" + map.getAdjacentHex(this, 5).getName());
        } else {
            hexsideLocations[5].setName("");
        }
	}

	// get the map
	public Map getMap() { return map;}

	// bridge methods
	public Bridge  getBridge(){ return bridge;}
	public void    setBridge(Bridge bridge){
		this.bridge = bridge;
	}

	public boolean hasBridge(){
        return (bridge != null);
	}

	// Property methods
	public boolean isSouthEastOnMap()   {return southEastOnMap;}
	public boolean isSouthOnMap()	   {return southOnMap;}
	public boolean isSouthWestOnMap()   {return southWestOnMap;}
	public boolean 	isNorthEastOnMap() {return northEastOnMap;}
	public boolean	isNorthOnMap(){return northOnMap;}
	public boolean 	isNorthWestOnMap()   {return northWestOnMap;}
	public boolean 	isHexsideOnMap(int hexside)   {

		switch (hexside){

		    case 0 : return isNorthOnMap();
		    case 1 : return isNorthEastOnMap();
		    case 2 : return isSouthEastOnMap();
		    case 3 : return isSouthOnMap();
		    case 4 : return isSouthWestOnMap();
		    case 5 : return isNorthWestOnMap();

		    default: return false;
		}
	}

	public int		getColumnNumber() {return columnNumber;}
	public void 	setColumnNumber(int newColumnNumber) {columnNumber = newColumnNumber;
	}

	public String   getName(){return name;}

	public int	    getRowNumber()			{return rowNumber;}
	public Polygon  getHexBorder()			{return hexBorder;}
	public Polygon  getExtendedHexBorder()	{return extendedHexBorder;}
	public Point	getHexCenter()			{return new Point((int) center.getX(), (int) center.getY());}
	public int      getBaseLevelofHex()		{return baseLevelofHex;}


    private boolean[] slopes = new boolean[6]; // flags for hexsides having slopes - all false by default
    private boolean[] rbrrembankments = new boolean[6]; // flags for hexsides having rr embankments - all false by default
    private boolean[] partialorchards = new boolean[6]; // flags for hexsides having partial orchards - all false by default
    /**
     * Set the hexside slopes/rrembankment and Partial Orchard flags
     * [0] is the top hexside and the others are clockwise from there
     */
    public void setSlopes(boolean[] slopes) {
        // must be an array of 6 flags;
        if(slopes.length != 6) {
            return;
        }
        this.slopes = slopes;
    }

    public void setRBrrembankments(boolean[] rbrrembankments) {
        // must be an array of 6 flags;
        if(rbrrembankments.length != 6) {
            return;
        }
        this.rbrrembankments = rbrrembankments;
    }
    public void setPartialOrchards(boolean[] partialorchards) {
        // must be an array of 6 flags;
        if(partialorchards.length != 6) {
            return;
        }
        this.partialorchards = partialorchards;
    }
    /**
     * @param hexside the hexside - 0 is the top hexside and the others are clockwise from there
     * @return true if hexside has slope
     */
    public boolean hasSlope(int hexside) {
        return slopes[hexside];
    }
    public boolean hasRRembankment(int hexside) {
        return rbrrembankments[hexside];
    }
    public boolean hasPartialOrchard(int hexside) {return partialorchards[hexside];}
	public Location getCenterLocation() { return centerLocation;}

	public void setHexBorder(Polygon newHexBorder) {
		hexBorder = newHexBorder;
	}

	public void setExtendedHexBorder(Polygon newHexBorder) {
		extendedHexBorder = newHexBorder;
	}

	public void setRowNumber(int newRowNumber) {
		rowNumber = newRowNumber;
	}

	public static int getOppositeHexside(int hexside){

		switch (hexside){
			case 0:
			case 1:
			case 2: return hexside + 3;
			case 3:
			case 4:
			case 5: return hexside - 3;
			default: return -1;
		}
	}

	/**
	 * @param l a location
	 * @return true if l is the center location or any location above/below the center location
	 */
	public boolean isCenterLocation(Location l) {

        if(centerLocation.equals(l)) {
            return true;
        }

		// center, up locations
		Location temp1 = centerLocation;
		while(temp1.getUpLocation() != null){
			if (l.equals(temp1.getUpLocation())){
				return true;
			}
			else {
				temp1 = temp1.getUpLocation();
			}
		}

		// down locations
		Location temp2 = centerLocation;
		while(temp2.getDownLocation() != null){
			if (l.equals(temp2.getDownLocation())){
				return true;
			}
			else {
				temp2 = temp2.getDownLocation();
			}
		}
		return false;
	}

	public int getLocationHexside(Location l){

		for(int x = 0; x < 6; x++) {
			if (l.equals(hexsideLocations[x])){
				return x;
			}
		}
		return -1;
	}

    public Location getSharedHexside(Hex adjacentHex){
        // ToDo complete this method
        return null;
    }

    /**
     * Set the depression terrain
     * @param terr the depression terrain - pass null to remove depression terrain
     */
    //ToDo check this method - is the hexsideLocations loop correct? seems recursive
    public void setDepressionTerrain(Terrain terr) {
		// change the depression terrain in the center location
		centerLocation.setDepressionTerrain(terr);
		// if we are removing the depression terrain (terr == null), ensure all hexside
		// depression terrain is also removed
		if (terr == null) {
			for(int x = 0; x < 6; x++){
				hexsideLocations[x].setDepressionTerrain(terr);
			}
		}
	}

	public void setHexsideDepressionTerrain(int side) {
		// change the depression terrain in the hexside location
		hexsideLocations[side].setDepressionTerrain(centerLocation.getDepressionTerrain());
	}

    /**
     * @return true if terrain is depression terrain
     */
    public boolean isDepressionTerrain() {
		return centerLocation.isDepressionTerrain();
	}

    /**
     * Resets the hex locations using the terrain information in the map terrain grid
     */
    public void resetTerrain(){
        //ToDo add all overlay and other terrain updates here

        // set the center location terrain
        Terrain centerLocationTerrain = getnearcenterLocationTerrain();
        int centerLocationElevation = getnearcenterLocationElevation();
        // fix center location when building misses the center dot
        if(!centerLocationTerrain.isBuilding() && getHexsideBuildingTerrain() != null) {
            centerLocationTerrain = getHexsideBuildingTerrain();
        }
        if (centerLocationTerrain  == null) {centerLocationTerrain = map.getTerrain("Open Ground");}
        // hack to deal with I24-I26 wooden warehouses on bdRO
        if (!centerLocationTerrain.isBuilding()) {
            Terrain firsttestforbuilding =null, secondtestforbuilding=null, thirdtestforbuilding=null, fourthtestforbuilding=null;
            int firsttestx = (int) (centerLocation.getLOSPoint().getX() + 5);
            int secondtestx = (int) (centerLocation.getLOSPoint().getX() - 5);
            int firsttesty= (int) (centerLocation.getLOSPoint().getY() + 5);
            int secondtesty = (int) (centerLocation.getLOSPoint().getY() - 5);
                if (map.onMap(firsttestx, (int) centerLocation.getLOSPoint().getY())) {firsttestforbuilding = map.getGridTerrain(firsttestx, (int) centerLocation.getLOSPoint().getY());}
                if (map.onMap(secondtestx, (int) centerLocation.getLOSPoint().getY())) {secondtestforbuilding = map.getGridTerrain(secondtestx, (int) centerLocation.getLOSPoint().getY());}
                if (map.onMap((int) (centerLocation.getLOSPoint().getX()), firsttesty)) {thirdtestforbuilding = map.getGridTerrain((int) (centerLocation.getLOSPoint().getX()), firsttesty);}
                if (map.onMap((int) (centerLocation.getLOSPoint().getX()), secondtesty)) {fourthtestforbuilding = map.getGridTerrain((int) (centerLocation.getLOSPoint().getX()), secondtesty);}
                if(firsttestforbuilding!=null && firsttestforbuilding.isBuilding()) {
                    centerLocationTerrain = firsttestforbuilding;
                }
                if (secondtestforbuilding!=null && secondtestforbuilding.isBuilding()) {
                    centerLocationTerrain = secondtestforbuilding;
                }
                if (thirdtestforbuilding!=null && thirdtestforbuilding.isBuilding()) {
                    centerLocationTerrain = thirdtestforbuilding;
                }
                if (fourthtestforbuilding!=null && fourthtestforbuilding.isBuilding()) {
                    centerLocationTerrain = fourthtestforbuilding;
                }
        }

        centerLocation.setTerrain(centerLocationTerrain);

        // add building level locations -multihex is always false here because not tested yet
        addBuildingLevels(centerLocationTerrain, false);

        // set the hexside location terrain
        for (int x = 0; x < 6; x++) {

            if (isHexsideOnMap(x)) {

                Terrain terrain =  map.getGridTerrain(
                        (int) (getHexsideLocation(x).getEdgeCenterPoint().getX()),
                        (int) getHexsideLocation(x).getEdgeCenterPoint().getY());

                if (rbrrembankments[x]){
                    terrain = map.getTerrain("Rrembankment");
                    hexsideTerrain[x]=terrain;
                }
                if (partialorchards[x]){
                    terrain = map.getTerrain("PartialOrchard");
                    hexsideTerrain[x]=terrain;
                }
                // avoid errors during cropping
                if(terrain == null){terrain= map.getTerrain("Open Ground");}

                // if no hexside terrain use opposite location hexside terrain
				final Hex oppositeHex = map.getAdjacentHex(this, x);
                if(oppositeHex != null){
                    final int oppositeHexside = (x + 3) % 6;
					final Terrain oppositeHexsideTerrain = map.getGridTerrain(
						(int)(oppositeHex.getHexsideLocation(oppositeHexside).getEdgeCenterPoint().getX()),
						(int)oppositeHex.getHexsideLocation(oppositeHexside).getEdgeCenterPoint().getY());
                    if (oppositeHexsideTerrain != null) {
                        if (!terrain.isHexsideTerrain() && oppositeHexsideTerrain.isHexsideTerrain()) {
                            terrain = oppositeHexsideTerrain;
                        }
                    }
                }


                if(terrain.isHexsideTerrain()) {
                    hexsideTerrain[x] = terrain;
                    if("Cliff".equals(terrain.getName())) {
                        hexsideHasCliff[x] = true;
                    }
                }
                getHexsideLocation(x).setTerrain(terrain);

                // test hexsides/verticies that should be out of play - such as maps with border areas
                if (terrain.getName().contains("OutOfBounds")) {
                    setHexsideOffMap(x);
                }
            }

        }


        // set the hex base height
        setBaseLevelofHex(centerLocationElevation);
        // set the depression terrain
        setDepressionTerrain();
        // set inherent terrain in the hex grid
        setInherentTerrain();
        // reset the hexside terrain
        resetHexsideTerrain();
        // correct for single hex bridges
        fixBridgesTunnelWater();
    }

    private void setHexsideOffMap(int x){
        switch (x){
            case 0 : northOnMap		= false;
                    return;
            case 1 : northEastOnMap  = false;
                    return;
            case 2 : southEastOnMap  = false;
                    return;
            case 3 : southOnMap		= false;
                    return;
            case 4 : southWestOnMap  = false;
                    return;
            case 5 : northWestOnMap  = false;
            default : return;
        }
    }


    /**
     * gets Terrain one pixel away from center point of hex
     * @return Terrain
     */
    public Terrain getnearcenterLocationTerrain(){
        if (map.onMap((int)centerLocation.getLOSPoint().getX()+1, (int)centerLocation.getLOSPoint().getY()-1 )){
            return map.getGridTerrain((int)centerLocation.getLOSPoint().getX()+1, (int)centerLocation.getLOSPoint().getY()-1 );
        }
        else if (map.onMap((int)centerLocation.getLOSPoint().getX()+1, (int)centerLocation.getLOSPoint().getY()+1 )){
            return map.getGridTerrain((int)centerLocation.getLOSPoint().getX()+1, (int)centerLocation.getLOSPoint().getY()+1 );
        }
        else if (map.onMap((int)centerLocation.getLOSPoint().getX()-1, (int)centerLocation.getLOSPoint().getY()+1 )){
            return map.getGridTerrain((int)centerLocation.getLOSPoint().getX()-1, (int)centerLocation.getLOSPoint().getY()+1 );
        }
        else if (map.onMap((int)centerLocation.getLOSPoint().getX()-1, (int)centerLocation.getLOSPoint().getY()- 1 )){
            return map.getGridTerrain((int)centerLocation.getLOSPoint().getX()-1, (int)centerLocation.getLOSPoint().getY()-1 );
        }
        return map.getGridTerrain((int)centerLocation.getLOSPoint().getX(), (int)centerLocation.getLOSPoint().getY() );

    }

    public int getnearcenterLocationElevation(){
        if (map.onMap((int)centerLocation.getLOSPoint().getX()+1, (int)centerLocation.getLOSPoint().getY()-1 )){
            return map.getGridElevation((int)centerLocation.getLOSPoint().getX()+1, (int)centerLocation.getLOSPoint().getY()-1 );
        }
        else if (map.onMap((int)centerLocation.getLOSPoint().getX()+1, (int)centerLocation.getLOSPoint().getY()+1 )){
            return map.getGridElevation((int)centerLocation.getLOSPoint().getX()+1, (int)centerLocation.getLOSPoint().getY()+1 );
        }
        else if (map.onMap((int)centerLocation.getLOSPoint().getX()-1, (int)centerLocation.getLOSPoint().getY()+1 )){
            return map.getGridElevation((int)centerLocation.getLOSPoint().getX()-1, (int)centerLocation.getLOSPoint().getY()+1 );
        }
        else if (map.onMap((int)centerLocation.getLOSPoint().getX()-1, (int)centerLocation.getLOSPoint().getY()- 1 )){
            return map.getGridElevation((int)centerLocation.getLOSPoint().getX()-1, (int)centerLocation.getLOSPoint().getY()-1 );
        }
        return map.getGridElevation((int)centerLocation.getLOSPoint().getX(), (int)centerLocation.getLOSPoint().getY() );

    }

    /**
     * This is a bit of hack for when buildings do not cover the hex center
     * so the hex terrain is open ground but should really be the building
     * @return the building terrain
     */
    private Terrain getHexsideBuildingTerrain(){

        for(int x = 0; x <6; x++) {

            // we need to read the terrain from the map as the hexside location may not be current when this is called
            Point p = hexsideLocations[x].getEdgeCenterPoint();
            Terrain terrain = map.getGridTerrain(p.x, p.y);
            if(terrain != null && terrain.isBuilding()) {
                return terrain;
            }
        }
        return null;
    }

    /**
     * This is a hack to check if a building is multi-hex or single hex
     * Used when creating cellars and rooftops
     * @return true if any hexside has building terrain
     */
    private boolean isMultihexBuilding() {
        for(int x = 0; x <6; x++) {

            // we need to read the terrain from the map as the hexside location may not be current when this is called
            Point p = hexsideLocations[x].getEdgeCenterPoint();
            Terrain terrain = map.getGridTerrain(p.x, p.y);
            if(terrain != null && terrain.isBuilding()) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return true if this hex contains bridge terrain
     */
    private boolean hasBridgeOrTunnelTerrain(){

        final Rectangle rectangle = getHexBorder().getBounds();
        for(int x = rectangle.x; x < rectangle.x + rectangle.width; x++) {
            for(int y = rectangle.y; y < rectangle.y + rectangle.height; y++) {

                if(getHexBorder().contains(x,y) &&
                        map.onMap(x,y) &&
                        (map.getGridTerrain(x,y).isBridge() || map.getGridTerrain(x, y).isTunnel())) {

                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Corrects hexes with single-hex bridges by adding a new location (either bridge or depression)
     */
    private void fixBridgesTunnelWater() {
       if (getName().contains("CCC15")){
           boolean reg = true;
       }
        if(hasBridgeOrTunnelTerrain()) {
            Location bridgeLocation = null;
            // determine if existing location is bridge, tunnel, water or depression terrain
            if (centerLocation.isDepressionTerrain()) {
                // need to add new bridge location
                final Location newLocation = new Location(centerLocation);
                newLocation.setDepressionTerrain(null);
                newLocation.setTerrain(getBridgeTerrain());
                // elevated road check
                int bridgeLevelInHex = getBridgeLocationAbsoluteLevel() - newLocation.getHex().getBaseLevelofHex();
                newLocation.setLevelInHex(bridgeLevelInHex);
                newLocation.setDownLocation(centerLocation);
                centerLocation.setUpLocation(newLocation);
                bridgeLocation = newLocation;
            }
            else if (centerLocation.getTerrain().isBridge()) {
                // need to add new depression location
                final Location newLocation = new Location(centerLocation);
                newLocation.setDepressionTerrain(getDepressionTerrain());
                // added by DR; this is a wonky fix to deal with bridges in non-zero level terrain; not sure why its needed but it works, otherwise bridges and depressions in valleys are two levels apart and those in hills are at same level
                int depressionadj = 1;
                if (baseLevelofHex == 0 && centerLocation.getLevelInHex() == 0) {
                    centerLocation.setLevelInHex(1);
                //}
                //else if (baseLevelofHex == 0) {
                //    depressionadj = 1;
                } else {
                    if (baseLevelofHex > 0) {
                        depressionadj = 2;
                    }
                }
                //ToDo check to see if this line is ever used and if it works properly
                newLocation.setLevelInHex(centerLocation.getLevelInHex() - depressionadj);
                newLocation.setTerrain(getDepressionTerrain());
                newLocation.setUpLocation(centerLocation);
                centerLocation.setDownLocation(newLocation);
                bridgeLocation = centerLocation;
            }
            else if (centerLocation.getTerrain().isTunnel()) {
                // need to add new terrain location above tunnel
                final Location newLocation = new Location(centerLocation);
                newLocation.setDepressionTerrain(null);
                newLocation.setTerrain(getRareTerrain(getName()));
                newLocation.setLevelInHex(centerLocation.getLevelInHex() + 1);
                newLocation.setDownLocation(centerLocation);
                centerLocation.setUpLocation(newLocation);
                //bridgeLocation = newLocation;
            }
            else if (centerLocation.getTerrain().isWaterTerrain()){
                // need to add new bridge location
                final Location newLocation = new Location(centerLocation);
                newLocation.setDepressionTerrain(null);
                int bridgeLevelInHex = getBridgeLocationAbsoluteLevel() - newLocation.getHex().getBaseLevelofHex();
                newLocation.setLevelInHex(bridgeLevelInHex);
                //newLocation.setLevelInHex(baseLevelofHex + depressionadj);
                newLocation.setTerrain(getBridgeTerrain());
                newLocation.setDownLocation(centerLocation);
                centerLocation.setUpLocation(newLocation);
                bridgeLocation = newLocation;
            }
            if (bridgeLocation != null) {
                setBridge(new Bridge(getBridgeTerrain(), getBridgeLocationAbsoluteLevel(), bridgeLocation,
                        true, new Point((int) center.getX(), (int) center.getY())));
            }
        }
    }

    private Terrain getBridgeTerrain(){

        final Rectangle rectangle = getHexBorder().getBounds();
        for(int x = rectangle.x; x < rectangle.x + rectangle.width; x++) {
            for(int y = rectangle.y; y < rectangle.y + rectangle.height; y++) {

                if(getHexBorder().contains(x,y) &&
                        map.onMap(x,y) &&
                        map.getGridTerrain(x,y).isBridge()) {

                    return map.getGridTerrain(x,y);
                }
            }
        }
        return null;
    }

    /**
     * @return return Terrain associated with special case hex -
     * add new cases as required when fixing los on boards
     * first case is underpass in Dinant II50
     * should be ok to use Hex name as test since these should be rare cases
     */
    private Terrain getRareTerrain(String hexname){
        if (hexname.contains("II50")){
            return getMap().getTerrain("Woods");
        }
        return getMap().getTerrain("Open Ground");
    }

    public void addBuildingLevels(Terrain centerLocationTerrain, boolean multihex){

        // add building locations
        if (centerLocationTerrain.isBuilding()) {

            // keep stairway if resetting a multi-level building
            boolean oldStairway = stairway &&
                    !"Stone Building, 1 Level".equals(centerLocation.getTerrain().getName()) &&
                    !"Wooden Building, 1 Level".equals(centerLocation.getTerrain().getName());

            // special case for marketplace
            if (centerLocationTerrain.getLOSCategory() == Terrain.LOSCategories.MARKETPLACE) {
                centerLocation.setTerrain(map.getTerrain("Open Ground"));
            }
            // add upper level building locations
            Location previousLocation = centerLocation;
            for (int level = 1; level <= centerLocationTerrain.getHeight(); level++) {

                // need to ignore buildings without upper level locations - bit of a hack so we can use the building height
                //if (multihex || (!multihex && !"Wooden Building".equals(centerLocationTerrain.getName()) &&
                if (!"Wooden Building".equals(centerLocationTerrain.getName()) &&
                        !"Stone Building".equals(centerLocationTerrain.getName()) &&
                        !"Huts".equals(centerLocationTerrain.getName()) &&
                        !"MultipleStone".equals(centerLocationTerrain.getName()) &&
                        !"MultipleWooden".equals(centerLocationTerrain.getName())) {

                    // prevent quasi-levels in Factory hexes without stairways
                    if ((centerLocationTerrain.getLOSCategory() == Terrain.LOSCategories.FACTORY) && !(stairway)) {

                    }
                    else {
                        //ToDo need to add other similar terrain
                        //add Steeple to name
                        String newlocname = "";
                        if (centerLocationTerrain.getName().contains("Steeple")){
                            newlocname =  " Steeple";
                        } else {
                            newlocname = centerLocation.getName();
                        }
                        final Location l = new Location(
                                newlocname + " Level " + level,
                                level,
                                centerLocation.getLOSPoint(),
                                centerLocation.getLOSPoint(),
                                null,
                                this,
                                centerLocationTerrain
                        );

                        previousLocation.setUpLocation(l);
                        l.setDownLocation(previousLocation);
                        previousLocation = l;
                    }
                }
            }

            // set inherent stairway
            stairway =
                    "Stone Building, 1 Level".equals(centerLocation.getTerrain().getName()) ||
                            "Wooden Building, 1 Level".equals(centerLocation.getTerrain().getName()) ||
                            oldStairway;

            // add cellars and rooftops to multihex non-factories
            // need to ignore buildings without upper level locations - bit of a hack so we can use the building height

            // cellars
            previousLocation = centerLocation;
            if (!"Wooden Building".equals(centerLocationTerrain.getName()) &&
                    !"Stone Building".equals(centerLocationTerrain.getName()) &&
                    !"Huts".equals(centerLocationTerrain.getName()) &&
                    !"MultipleStone".equals(centerLocationTerrain.getName()) &&
                    !"MultipleWooden".equals(centerLocationTerrain.getName()) &&
                    !(centerLocationTerrain.getLOSCategory() == Terrain.LOSCategories.FACTORY)) {
                //if (multihex || isMultihexBuilding()) {
                    Terrain cellarterrain;
                    cellarterrain = map.getTerrain("Cellar");
                    final Location l = new Location(
                            centerLocation.getName() + " Cellar ",
                            -1,
                            centerLocation.getLOSPoint(),
                            centerLocation.getLOSPoint(),
                            null,
                            this,
                            cellarterrain
                    );

                    previousLocation.setDownLocation(l);
                    l.setUpLocation(previousLocation);
                //}
            }

            // rooftops
            previousLocation = centerLocation;
            // need to ignore buildings without upper level locations - bit of a hack so we can use the building height
            if (!"Wooden Building".equals(centerLocationTerrain.getName()) &&
                    !"Stone Building".equals(centerLocationTerrain.getName()) &&
                    !"Huts".equals(centerLocationTerrain.getName()) &&
                    !"MultipleStone".equals(centerLocationTerrain.getName()) &&
                    !"MultipleWooden".equals(centerLocationTerrain.getName()) &&
                    !centerLocationTerrain.isRoofless()) {

                //if (multihex || isMultihexBuilding()) {

                Terrain roofterrain;
                roofterrain = map.getTerrain("Rooftop");
                // move to top level
                int level = 0;
                while (previousLocation.getUpLocation() != null) {
                    previousLocation = previousLocation.getUpLocation();
                    level = level + 1;
                }
                // steeple test - don't add rooftop
                if (!("Steeple, 1 level".equals(centerLocationTerrain.getName()) && level == 1) &&
                        !("Steeple, 2 level".equals(centerLocationTerrain.getName()) && level == 2)) {
                    if (centerLocationTerrain.getLOSCategory() == Terrain.LOSCategories.FACTORY) {
                        level = centerLocationTerrain.getHeight();
                    }

                    final Location l = new Location(
                            centerLocation.getName() + " Rooftop ",
                            level + 1,
                            centerLocation.getLOSPoint(),
                            centerLocation.getLOSPoint(),
                            null,
                            this,
                            roofterrain
                    );

                    previousLocation.setUpLocation(l);
                    l.setDownLocation(previousLocation);
                }
                fixspecialcasesAddRooftops(); // handles RO wooden warehouses and SK transform (all buildings are single story)
            }
        }
    }
    private Terrain getDepressionTerrain(){

        final Rectangle rectangle = getHexBorder().getBounds();
        for(int x = rectangle.x; x < rectangle.x + rectangle.width; x++) {
            for(int y = rectangle.y; y < rectangle.y + rectangle.height; y++) {

                if(getHexBorder().contains(x,y) &&
                        map.onMap(x,y) &&
                        map.getGridTerrain(x ,y).isDepression()) {

                    return map.getGridTerrain(x ,y);
                }
            }
        }

        return null;
    }
    /**
     * Set the depression terrain
     */
    private void setDepressionTerrain(){

        if (centerLocation.getTerrain().isDepression()){
            centerLocation.setDepressionTerrain(centerLocation.getTerrain());
        }
        else if(centerLocation.getDepressionTerrain() == null) {

        }
        else if (centerLocation.getDepressionTerrain().isDepression()){
            centerLocation.setTerrain(centerLocation.getDepressionTerrain());
        }
    }

    /**
     * If the hex contains inherent terrain set center location to that terrain type
     */
    private void setInherentTerrain(){

        final Rectangle rectangle = getHexBorder().getBounds();
        Terrain terrain = null;
        for(int x = rectangle.x; x < rectangle.x + rectangle.width && terrain == null && x < map.getGridWidth(); x++) {
            for(int y = rectangle.y; y < rectangle.y + rectangle.height  && terrain == null; y++) {

                if(rectangle.getBounds().contains(x,y) &&
                        map.onMap(x,y)  &&
                        (x < map.getGridWidth()) &&  //these two lines are to ensure point is within the terrain grid
                        (x >= 0) &&
                        map.getGridTerrain(x ,y).isInherentTerrain() &&
					getNearestLocation(x, y).equals(centerLocation)) {
                    terrain = map.getGridTerrain(x ,y);
                }
            }
        }

        if(terrain != null) {
            centerLocation.setTerrain(terrain);
        }
    }

    public void resetHexsideTerrain() {

		for (int x = 0; x < 6; x++) {

            // this hexside on the map?
            if (isHexsideOnMap(x)) {

				final Location l = getHexsideLocation(x);
				Terrain t = map.getGridTerrain((int)(l.getEdgeCenterPoint().getX()), (int)l.getEdgeCenterPoint().getY());
                if (t != null && t.isOpen()){
                    t = checkWallHedgeGap(l);
                }
				// avoid errors during cropping
                if(t == null){t = map.getTerrain("Open Ground");}

				if (t.isHexsideTerrain()) {

                    setHexsideTerrain(x, t);
                }
                else if (t.isDepression()) {

                    l.setDepressionTerrain(t);
                }

                // if adjacent to hexside terrain, make it the same
                final Hex h2 = map.getAdjacentHex(this, x);
                if (h2 != null && h2.getHexsideTerrain(getOppositeHexside(x)) != null) {

                    setHexsideTerrain(x, h2.getHexsideTerrain(getOppositeHexside(x)));
                }

            }
        }
    }
    public Terrain checkWallHedgeGap (Location l){
        int firstx = 0, firsty = 0, secondx = 0, secondy = 0;
        int hexside = l.getHex().getLocationHexside(l);
        switch (hexside){
            case 0:
                //(x₁ + x₂)/2, (y₁ + y₂)/2
                firstx = (int) ((hexBorder.xpoints[0] + l.getEdgeCenterPoint().getX())/2);
                firsty = (int) ((hexBorder.ypoints[0] + l.getEdgeCenterPoint().getY())/2);
                secondx = (int) ((hexBorder.xpoints[1] + l.getEdgeCenterPoint().getX())/2);
                secondy = (int) ((hexBorder.ypoints[1] + l.getEdgeCenterPoint().getY())/2);
                break;

            case 3:
                firstx = (int) ((hexBorder.xpoints[4] + l.getEdgeCenterPoint().getX())/2);
                firsty = (int) ((hexBorder.ypoints[4] + l.getEdgeCenterPoint().getY())/2);
                secondx = (int) ((hexBorder.xpoints[3] + l.getEdgeCenterPoint().getX())/2);
                secondy = (int) ((hexBorder.ypoints[3] + l.getEdgeCenterPoint().getY())/2);
                break;

            case 1:
                firstx = (int) ((hexBorder.xpoints[1] + l.getEdgeCenterPoint().getX())/2);
                firsty = (int) ((hexBorder.ypoints[1] + l.getEdgeCenterPoint().getY())/2);
                secondx = (int) ((hexBorder.xpoints[2] + l.getEdgeCenterPoint().getX())/2);
                secondy = (int) ((hexBorder.ypoints[2] + l.getEdgeCenterPoint().getY())/2);
                break;
            case 4:
                firstx = (int) ((hexBorder.xpoints[5] + l.getEdgeCenterPoint().getX())/2);
                firsty = (int) ((hexBorder.ypoints[5] + l.getEdgeCenterPoint().getY())/2);
                secondx = (int) ((hexBorder.xpoints[4] + l.getEdgeCenterPoint().getX())/2);
                secondy = (int) ((hexBorder.ypoints[4] + l.getEdgeCenterPoint().getY())/2);
                break;
            case 2:
                firstx = (int) ((hexBorder.xpoints[3] + l.getEdgeCenterPoint().getX())/2);
                firsty = (int) ((hexBorder.ypoints[3] + l.getEdgeCenterPoint().getY())/2);
                secondx = (int) ((hexBorder.xpoints[2] + l.getEdgeCenterPoint().getX())/2);
                secondy = (int) ((hexBorder.ypoints[2] + l.getEdgeCenterPoint().getY())/2);
                break;
            case 5:
                firstx = (int) ((hexBorder.xpoints[0] + l.getEdgeCenterPoint().getX())/2);
                firsty = (int) ((hexBorder.ypoints[0] + l.getEdgeCenterPoint().getY())/2);
                secondx = (int) ((hexBorder.xpoints[5] + l.getEdgeCenterPoint().getX())/2);
                secondy = (int) ((hexBorder.ypoints[5] + l.getEdgeCenterPoint().getY())/2);
                break;

        }
        if (getMap().onMap(firstx, firsty )) {
            if (getMap().getGridTerrain(firstx, firsty).getName().equals("Wall")) {
                return getMap().getTerrain("Wall");
            }
            else if (getMap().getGridTerrain(firstx, firsty).getName().equals("Hedge")) {
                return getMap().getTerrain("Hedge");
            }
            else {
                return null;
            }
        } else if (getMap().onMap(secondx, secondy )) {
            if(getMap().getGridTerrain(secondx , secondy).getName().equals("Wall")){
                return getMap().getTerrain("Wall");
            }
            else if (getMap().getGridTerrain(secondx, secondy).getName().equals("Hedge")) {
                return getMap().getTerrain("Hedge");
            }
            else {
                return null;
            }
        }
        return null;
    }
	public Terrain getHexsideTerrain(int side) {

		return hexsideTerrain[side];
	}

	public boolean hasCliff(int side) {

		return hexsideHasCliff[side];
	}

	public void setHexsideTerrain(int side, Terrain terr) {

		// removing?
		if (terr == null){
			hexsideTerrain[side] = null;
			hexsideHasCliff[side] = false;
		}
        else if(terr.isHexsideTerrain()) {
            hexsideTerrain[side] = terr;
            if(terr.isCliff()) {
                hexsideHasCliff[side] = true;
            }
        }
	}

	public Location getHexsideLocation(int hexside){
        if (!(hexside ==-1)) {
            return hexsideLocations[hexside];
        }
        else {
            return hexsideLocations[0];
        }

	}

	public void setHexsideLocationTerrain(int hexside, Terrain terr){

		hexsideLocations[hexside].setTerrain(terr);
        // removing?
        if (terr == null){

            hexsideLocations[hexside].setTerrain(getMap().getTerrain("Open Ground"));
        }
        else if(terr.isHexsideTerrain()) {
            hexsideTerrain[hexside] = terr;
        }
        //ToDo test and make sure (1) this works and works properly with the rest of los
        else if(terr.isInherentTerrain()) {
            hexsideTerrain[hexside] = terr;
        }
	}

	public void setBaseLevelofHex(int levelofHex) {

		baseLevelofHex = levelofHex;
	}

    public int getBridgeLocationAbsoluteLevel(){
        for (int x = 0; x < 6; x++ ) {
            Terrain hexsideterrain = getHexsideLocation(x).getTerrain();
            if (hexsideterrain != null && !hexsideterrain.isDepression() && hexsideterrain.isRoad()) {
                return map.getGridElevation(((int) getHexsideLocation(x).getEdgeCenterPoint().getX()), ((int) getHexsideLocation(x).getEdgeCenterPoint().getY()));
            }
        }
        return getBaseLevelofHex() +1;  // default if loop above returns no value
    }
	// geometric methods
	public boolean  contains(int x, int y)			{
        return hexBorder.getBounds().contains(x,y) && hexBorder.contains(x, y);
    }
	public boolean  containsExtended(int x, int y)	{return extendedHexBorder.contains(x, y);}
	public boolean  contains(Point p)				{return hexBorder.contains(p);}

	// nearest Hexside aiming point
	public Location getNearestLocation(int x, int y) {
        // get distance to center
		double  distance	 = Point2D.distance(x, y,
			centerLocation.getLOSPoint().getX(),
			centerLocation.getLOSPoint().getY());
		Location currentLocation = centerLocation;

		// compare distance to center to distances to vertices
		for(int side = 0; side < 6; side++) {

			// screen out locations off the map
			if (side == 0 && northOnMap 	||
				side == 1 && northEastOnMap 	||
				side == 2 && southEastOnMap 	||
				side == 3 && southOnMap	 	||
				side == 4 && southWestOnMap 	||
				side == 5 && northWestOnMap){

				final double nextDistance = Point2D.distance(x, y,
					hexsideLocations[side].getEdgeCenterPoint().getX(),
					hexsideLocations[side].getEdgeCenterPoint().getY()
				);

				// side is closer?
				if (nextDistance < distance) {

					distance = nextDistance;
		  			currentLocation = hexsideLocations[side];
				}
			}
		}

		return currentLocation;
	}
    // nearest of two Hexsides to a given point
    public int getNearestHexside(int x, int y, int side1, int side2) {

        // get distance to center
        double  firstDistance	 = Point2D.distance(x, y,
                hexsideLocations[side1].getEdgeCenterPoint().getX(),
                hexsideLocations[side1].getEdgeCenterPoint().getY());

        double secondDistance = Point2D.distance(x, y,
                hexsideLocations[side2].getEdgeCenterPoint().getX(),
                hexsideLocations[side2].getEdgeCenterPoint().getY());

        // side is closer?
        if (firstDistance < secondDistance) {
            return side1;
        } else {
            return side2;
        }

    }

	// is the hex touched by the given rectangle
	public boolean isTouchedBy(Rectangle rect) {

        return hexBorder.intersects(rect);
	}

	// change all terrain within hex
	public void changeAllTerrain(Terrain fromTerrain, Terrain toTerrain, Shape s){

		final boolean containsCenter =  s.contains(centerLocation.getLOSPoint());

		// change the center location
		if (centerLocation.getTerrain().getType() == fromTerrain.getType() && containsCenter){

			centerLocation.setTerrain(toTerrain);
		}
		if (centerLocation.getDepressionTerrain() != null && centerLocation.getDepressionTerrain().getType() == fromTerrain.getType()  && containsCenter){

			setDepressionTerrain(toTerrain);
		}

		// change the hexside locations
		for (int x = 0; x < 6; x++){

			if (hexsideLocations[x].getTerrain().getType() == fromTerrain.getType() && s.contains(hexsideLocations[x].getEdgeCenterPoint())){

				hexsideLocations[x].setTerrain(toTerrain);
			}
			if (hexsideLocations[x].getDepressionTerrain() != null && hexsideLocations[x].getDepressionTerrain().getType() == fromTerrain.getType() && s.contains(hexsideLocations[x].getEdgeCenterPoint())){

				hexsideLocations[x].setDepressionTerrain(toTerrain);
			}
		}

		// change the edge terrain locations
		for (int x = 0; x < 6; x++){

			if (hexsideTerrain[x] != null && hexsideTerrain[x].getType() == fromTerrain.getType() && s.contains(hexsideLocations[x].getEdgeCenterPoint())){

				hexsideTerrain[x] = toTerrain;
			}
		}
	}

	public void flip(Hex flipdestinationhex){

		// transform the hex polygons

		// flip the points in the center location
		flipHexPoint(centerLocation.getEdgeCenterPoint(), flipdestinationhex.centerLocation.getEdgeCenterPoint());
		flipHexPoint(centerLocation.getLOSPoint(), flipdestinationhex.centerLocation.getLOSPoint());
		flipHexPoint(centerLocation.getAuxLOSPoint(), flipdestinationhex.centerLocation.getAuxLOSPoint());
        //ToDo test this code
        Point centerpoint = new Point((int) center.getX(), (int) center.getY());
        Point destinationcenterpoint = new Point((int) flipdestinationhex.center.getX(), (int) flipdestinationhex.center.getY());
        flipHexPoint(centerpoint, destinationcenterpoint);
        centerLocation.getHex().center.x = centerpoint.getX();
        centerLocation.getHex().center.y = centerpoint.getY();
        centerDot.x = centerpoint.getX();
        centerDot.y = centerpoint.getY();
		// flip the points in the hexside locations
		for (int x = 0; x < 6; x++){

			flipHexPoint(hexsideLocations[x].getEdgeCenterPoint(), flipdestinationhex.hexsideLocations[x].getEdgeCenterPoint());
			flipHexPoint(hexsideLocations[x].getLOSPoint(), flipdestinationhex.hexsideLocations[x].getLOSPoint());
			flipHexPoint(hexsideLocations[x].getAuxLOSPoint(), flipdestinationhex.hexsideLocations[x].getAuxLOSPoint());
		}

		// shuffle the indexes of the hexside variables
		boolean  bTemp;
		for (int x = 0; x < 3; x++){

			final Location lTemp = hexsideLocations[x];
			bTemp = hexsideHasCliff[x];
			final Terrain tTemp = hexsideTerrain[x];
			hexsideLocations[x]     = hexsideLocations[x + 3];
			hexsideHasCliff[x]         = hexsideHasCliff[x + 3];
			hexsideTerrain[x]          = hexsideTerrain[x + 3];
			hexsideLocations[x + 3] = lTemp;
			hexsideHasCliff[x + 3]     = bTemp;
			hexsideTerrain[x + 3]      = tTemp;
		}

		// shuffle the "on map" flags
		bTemp       = northOnMap;
		northOnMap  = southOnMap;
		southOnMap  = bTemp;
		bTemp = northEastOnMap;
		northEastOnMap  = southWestOnMap;
		southWestOnMap  = bTemp;
		bTemp           = southEastOnMap;
		southEastOnMap  = northWestOnMap;
		northWestOnMap   = bTemp;

        // shuffle the slope flags
        bTemp = slopes[0];
        slopes[0] = slopes[3];
        slopes[3] = bTemp;
        bTemp = slopes[1];
        slopes[1] = slopes[4];
        slopes[4] = bTemp;
        bTemp = slopes[2];
        slopes[2] = slopes[5];
        slopes[5] = bTemp;

        // up and down locations
		Location l = centerLocation.getUpLocation();
        while (l != null){
			flipHexPoint(l.getLOSPoint(), flipdestinationhex.centerLocation.getLOSPoint());
			flipHexPoint(l.getAuxLOSPoint(), flipdestinationhex.centerLocation.getAuxLOSPoint());
			l = l.getUpLocation();
        }

		Location l2 = centerLocation.getDownLocation();
        while (l2 != null) {
            flipHexPoint(l2.getLOSPoint(), flipdestinationhex.centerLocation.getLOSPoint());
            flipHexPoint(l2.getAuxLOSPoint(), flipdestinationhex.centerLocation.getAuxLOSPoint());
            l2 = l2.getDownLocation();
        }

		// flip bridge
		if (bridge != null){
            flipdestinationhex.setBridge(bridge);
			flipHexPoint(bridge.getCenter(), flipdestinationhex.bridge.getCenter());

			bridge.setRotation(bridge.getRotation() >= 180 ? bridge.getRotation() - 180 : bridge.getRotation() + 180);
		}
	}

	private void flipHexPoint(Point p, Point destinationp){

		p.x = destinationp.x;
        p.y = destinationp.y;
	}

	public void copy(Hex h){

            // ToDo test this and use if works
/*
	Note: When a "half hex" is being copied, no attempt is made to resolve
	conflicting terrain types or ground level elevations. It is assumed the
	terrain types of the center location are the same and upper/lower levels
	will never be present.

*/
		// copy hex values
		name 		= h.getName();
		baseLevelofHex = h.getBaseLevelofHex();

		// copy the center location
		centerLocation.copyLocation(h.getCenterLocation());

		// copy upper/lower level locations
		Location current = centerLocation;
		Location source  = h.getCenterLocation().getUpLocation();
		while (source != null){

			// create a new location
			final Location temp = new Location (
				source.getName(),
				source.getLevelInHex(),
				(Point) current.getLOSPoint().clone(),
				(Point) current.getAuxLOSPoint().clone(),
				(Point) current.getEdgeCenterPoint().clone(),
				this,
                    source.getTerrain()
			);
			temp.copyLocation(source);

			// set up/down links
			current.setUpLocation(temp);
			temp.setDownLocation(current);

			// increment the pointers
			current = current.getUpLocation();
			source  = source.getUpLocation();
		}
		Location current2 = centerLocation;
		Location source2  = h.getCenterLocation().getDownLocation();
		while (source2 != null){

			// create a new location
			final Location temp = new Location (
				source2.getName(),
				source2.getLevelInHex(),
				(Point) current2.getLOSPoint().clone(),
				(Point) current2.getAuxLOSPoint().clone(),
				(Point) current2.getEdgeCenterPoint().clone(),
				this,
                    source2.getTerrain()
			);
			temp.copyLocation(source2);

			// set up/down links
			current2.setDownLocation(temp);
			temp.setUpLocation(current2);

			// increment the pointers
			current2 = current2.getDownLocation();
			source2  = source2.getDownLocation();
		}

		// set the hexside locations
		if (northOnMap     && h.isNorthOnMap())     {
            hexsideLocations[0].copyLocation(h.getHexsideLocation(0));
            hexsideTerrain[0]  = h.getHexsideTerrain(0);
	        hexsideHasCliff[0] = h.hasCliff(0);
        }
		if (northEastOnMap && h.isNorthEastOnMap()) {
            hexsideLocations[1].copyLocation(h.getHexsideLocation(1));
            hexsideTerrain[1]  = h.getHexsideTerrain(1);
	        hexsideHasCliff[1] = h.hasCliff(1);
        }
		if (southEastOnMap && h.isSouthEastOnMap()) {
            hexsideLocations[2].copyLocation(h.getHexsideLocation(2));
            hexsideTerrain[2]  = h.getHexsideTerrain(2);
	        hexsideHasCliff[2] = h.hasCliff(2);
        }
		if (southOnMap     && h.isSouthOnMap()) {
            hexsideLocations[3].copyLocation(h.getHexsideLocation(3));
            hexsideTerrain[3]  = h.getHexsideTerrain(3);
	        hexsideHasCliff[3] = h.hasCliff(3);
        }
		if (southWestOnMap && h.isSouthWestOnMap()) {
            hexsideLocations[4].copyLocation(h.getHexsideLocation(4));
            hexsideTerrain[4]  = h.getHexsideTerrain(4);
	        hexsideHasCliff[4] = h.hasCliff(4);
        }
		if (northWestOnMap && h.isNorthWestOnMap()) {
            hexsideLocations[5].copyLocation(h.getHexsideLocation(5));
            hexsideTerrain[5]  = h.getHexsideTerrain(5);
	        hexsideHasCliff[5] = h.hasCliff(5);
        }

		// bridges
		if (bridge == null && h.getBridge() != null){

			setBridge(new Bridge(
				h.getBridge().getTerrain(),
				h.getBridge().getRoadLevel(),
				//h.getBridge().getRotation(),
				new Location(),
				h.getBridge().isSingleHex(),
				(Point) h.getBridge().getCenter().clone()
			));
		}

        //stairways and slopes
        stairway = h.hasStairway();
        slopes = h.getSlopes();

        rbrrembankments=h.getRBrrembankments();
        partialorchards = h.getPartialOrchards();
	}

    private boolean[] getSlopes() {
        return slopes;
    }

    public boolean[] getRBrrembankments() {
        return rbrrembankments;
    }

    public boolean[] getPartialOrchards() {
        return partialorchards;
    }

    public boolean hasStairway() {
        return stairway;
    }

    public void setStairway(Boolean stairway) {
        this.stairway = stairway;
    }

    public void resetHexFlags() {
        setHexFlags();
    }

    //support OffBoardObservers
    public void setOBO(int OBOlevel) {
        Terrain terrain = map.getTerrain("OffBObserver");
        final Location l = new Location(
                centerLocation.getName() + " OffBObserver",
                OBOlevel,
                centerLocation.getLOSPoint(),
                centerLocation.getLOSPoint(),
                null,
                this,
                terrain
        );

        centerLocation.setUpLocation(l);
        l.setDownLocation(centerLocation);

    }
    public void setvirtualLocation(double newlevel, Location currentLocation, String direction) {
        Terrain terrain = map.getTerrain("Open Ground");
        String virtuallabel;
        if (newlevel== 10 ) {
            virtuallabel = " Aerial LOS";
        }else if (newlevel ==-3){
            virtuallabel = " Bedrock!";
        } else {
            virtuallabel = " Virtual Location";
        }
        final Location l = new Location(
                centerLocation.getName() + virtuallabel,
                (int) newlevel,
                centerLocation.getLOSPoint(),
                centerLocation.getLOSPoint(),
                null,
                this,
                terrain
        );
        if (direction.equals("up")) {
            currentLocation.setUpLocation(l);
            l.setDownLocation(currentLocation);
        } else {
            currentLocation.setDownLocation(l);
            l.setUpLocation(currentLocation);
        }
    }
    // this method should only be used when extending the hex border to handle hexside terrain covered by an overlay
    // in many cases trace amounts of wall/hedges are outside the overlay but must be reset to OG
    public void setOverlayBorder(){
        int ovrborder = 10;
        if (hexWidth > 168 && hexHeight > 194) {
            ovrborder =20;
        }

        // the length of the a hexside equals the distance from the center point to the vertexes
        // final double hexside = hexHeight/(2.0*cos(Math.toRadians(30.0)));
        final double hexside = hexWidth*2.0/3.0;
        final double verticalOffset = hexHeight/2.0;
        final double x = centerDot.getX();
        final double y = centerDot.getY();

        // [0] is the left-most vertex on the top hexside and the other points are clockwise from there
        Point2D.Double[] vertexPoints = new Point2D.Double[6];
        vertexPoints[0] = fixMapEdgePoints(-hexside / 2.0 + x, -verticalOffset + y);
        vertexPoints[1] = fixMapEdgePoints(hexside / 2.0 + x, -verticalOffset + y);
        vertexPoints[2] = fixMapEdgePoints(hexside + x, y);
        vertexPoints[3] = fixMapEdgePoints(hexside / 2.0 + x, verticalOffset + y);
        vertexPoints[4] = fixMapEdgePoints(-hexside / 2.0 + x, verticalOffset + y);
        vertexPoints[5] = fixMapEdgePoints(-hexside + x, y);
        for (int i = 0; i < 6; i++) {

            // create the hex borders - overlay being 5 or 10 pixels larger

            switch (i) {
                case 0:
                    hexOverlayBorder.addPoint((int) vertexPoints[i].x - ovrborder, (int) vertexPoints[i].y - ovrborder);
                    break;
                case 1:
                    hexOverlayBorder.addPoint((int) vertexPoints[i].x + ovrborder, (int) vertexPoints[i].y - ovrborder);
                    break;
                case 2:
                    hexOverlayBorder.addPoint((int) vertexPoints[i].x + ovrborder, (int) vertexPoints[i].y);
                    break;
                case 3:
                    hexOverlayBorder.addPoint((int) vertexPoints[i].x + ovrborder, (int) vertexPoints[i].y + ovrborder);
                    break;
                case 4:
                    hexOverlayBorder.addPoint((int) vertexPoints[i].x - ovrborder, (int) vertexPoints[i].y + ovrborder);
                    break;
                case 5:
                    hexOverlayBorder.addPoint((int) vertexPoints[i].x - ovrborder, (int) vertexPoints[i].y);
                    break;
            }

        }


    }
    public Polygon getoverlayborder(){
        return hexOverlayBorder;
    }

    private void fixspecialcasesAddRooftops(){
        // use this routine to fix special cases with rooftops
        // 1. RO Wooden warehouses
        // 2. Wooden Building hexes when Sk (all buildings are single story applied).
        Terrain centerLocationTerrain = getCenterLocation().getTerrain();
        // 1. RO Wooden warehouses
        if ("Wooden Building".equals(centerLocationTerrain.getName()) &&
            (this.getName().equals("I21") ||
            this.getName().equals("I22") ||
            this.getName().equals("I23") ||
            this.getName().equals("I24") ||
            this.getName().equals("I25") ||
            this.getName().equals("I26") ||
            this.getName().equals("I29") ||
            this.getName().equals("I30") ||
            this.getName().equals("J21") ||
            this.getName().equals("J22") ||
            this.getName().equals("J23") ||
            this.getName().equals("J24") ||
            this.getName().equals("J25") ||
            this.getName().equals("J26")
                    )) {
                // 2nd part of bdRO hack to enable roofs on I24, I25, I26, I29 and I30
                //ToDo check if the following code is needed/works properly as it does not seem to be used
                /*if (this.getName().equals("I24") || this.getName().equals("I25") || this.getName().equals("I29")) {
                    Point p = hexsideLocations[3].getEdgeCenterPoint();
                    Terrain terrain = map.getGridTerrain(p.x - 5, p.y);

                } else if (this.getName().equals("I26") || this.getName().equals("I30")) {
                    Point p = hexsideLocations[0].getEdgeCenterPoint();
                    Terrain terrain = map.getGridTerrain(p.x - 5, p.y);

                }*/
                // 1. & 2. Wooden Building hexes when Sk (all buildings are single story applied).
                Terrain roofterrain = map.getTerrain("Rooftop");
                final Location l = new Location(
                        centerLocation.getName() + " Rooftop ",
                        1,
                        centerLocation.getLOSPoint(),
                        centerLocation.getLOSPoint(),
                        null,
                        this,
                        roofterrain
                );

                centerLocation.setUpLocation(l);
                l.setDownLocation(centerLocation);
        }
    }

    public boolean isPointOnHexside(double x, double y, int hexside, int startint, int stopint){
        // A small tolerance value for floating-point comparisons
        final double EPSILON = 1; //1e-9;
        // Point variables
        Location hexsideloc = getHexsideLocation(hexside);
        Point A = new Point((int)hexsideloc.getLOSPoint().getX(), (int)hexsideloc.getLOSPoint().getY());
        Point B = new Point((int)hexsideloc.getAuxLOSPoint().getX(), (int)hexsideloc.getAuxLOSPoint().getY());
        Point P = new Point((int)x, (int)y);
        // use for loops to test a pixel band for the hexside; startint and stopint define width of band
        for (int testx = -startint ; testx < stopint ; testx++) {
            for (int testy = -startint; testy < stopint; testy++) {
                if (Line2D.ptSegDist(A.x, A.y, B.x, B.y, P.x + testx, P.y + testy) < EPSILON) {return true;}
            }
        }
        return false;
    }
}

