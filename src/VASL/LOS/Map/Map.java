/*
 * Copyright (c) 2000-2013 by David Sullivan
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

import VASL.Gamedata.IllumGunFlashMetadata;
import VASL.Gamedata.IllumGunFlash;
import VASL.LOS.counters.CounterMetadata;
import VASL.build.module.ASLMap;
import VASL.build.module.ScenInfo;
import VASL.build.module.map.boardArchive.BoardArchive;
import VASL.build.module.map.boardArchive.RBrrembankments;
import VASL.build.module.map.boardArchive.PartialOrchards;
import VASL.build.module.map.boardArchive.Slopes;

import VASL.LOS.VASLGameInterface;
import VASL.LOS.counters.OBA;
import VASL.LOS.counters.Smoke;
import VASL.LOS.counters.Vehicle;
import VASL.build.module.map.boardPicker.ASLBoard;
import VASL.build.module.map.boardPicker.VASLBoard;
import VASSAL.build.GameModule;
import VASSAL.build.module.map.boardPicker.Board;
import VASSAL.counters.GamePiece;
import VASSAL.counters.PieceIterator;
import VASSAL.counters.Stack;
import VASSAL.tools.imageop.GamePieceOpImpl;

import java.awt.*;
import java.awt.geom.Line2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * The <code>Map</code> class is the map API.
 * The map uses two data structures to represent the logical map: a terrain/elevation grids and a hex grid.
 * The terrain/elevation grids contains a physical representation of the image terrain/elevation where one point
 * in the grid corresponds to one pixel in the map image. The upper-left pixel is (0,0).
 * The hex grid contains the information that is specific to each hex and uses the
 * following coordinate system: the upper-left most hex (A1) is (0,0), A2 would be (0,1),
 * B0 would be (1,0), and so on.
 * Note that normally the number of hexes in each column will depend upon whether the column is odd or even.
 * However, there are some maps (DaE) that contain an equal number of rows in each column
 */
public class Map  {

    // default hex geometry
    private double hexHeight = 0; //BoardArchive.GEO_HEX_HEIGHT;  don't use anymore
    private double hexWidth = 0; //BoardArchive.GEO_HEX_WIDTH;

    // terrain names which is used a number of times
    //ToDo review use of these variables and add others
    private final static String HILLOCK = "Hillock";
    private final static String WALL = "Wall";
    private final static String HEDGE = "Hedge";
    private final static String BOCAGE = "Bocage";
    private final static String PARTIALORCHARD = "PartialOrchard";
    private final static String STONE_RUBBLE = "Stone Rubble";
    private final static String WOODEN_RUBBLE = "Wooden Rubble";
    private final static String GRAIN = "Grain";
    private final static String BRUSH = "Brush";

    // the "upper left" hex - even if it's not A1 (e.g. boards 1b-6b) 
    private double A1CenterX;
    private double A1CenterY;

    // width and height of the map in hexes
    private final int width;
    private final int height;

    // width and height of the terrain grid
    private int	gridWidth;
    private int	gridHeight;

    // map information
    private char[][] terrainGrid;  		// terrain for each pixel
    private byte[][] elevationGrid;  	// height for each pixel
    private Hex[][]	 hexGrid;			// hex array [column][row]

    // variables to support cropping/flipping
    private String cropconfiguration;
    //ToDo fix all useages as no longer using this
    private String flipconfiguration ="";
    // terrain type codes
    private Terrain[] terrainList = new Terrain[256];

    // map terrain names to the terrain objects
    private static HashMap<String, Terrain> terrainNameMap;

    // the hillocks
    private HashSet<Hillock> hillocks = new HashSet<Hillock>();
    // used in losonoverlays
    public HashMap<VASL.LOS.Map.Hex, VASL.LOS.Map.Terrain> inhhexes = new HashMap<VASL.LOS.Map.Hex, VASL.LOS.Map.Terrain>();

    /**
     * THIS CONSTRUCTOR IS USED BY LOSGUI ONLY; there is a separate constructor for use by VASL
     * Constructs a new <code>Map</code> object using custom hex size and explicit image size.
     * A standard geomorphic map board is 10 x 33 hexes.
     * @param hexWidth the of a hex in pixels
     * @param hexHeight the height of a hex in pixels
     * @param width the width of the map in hexes
     * @param height the height of the map in hexes
     * @param A1CenterX x-offset of the A1 hex center dot
     * @param A1CenterY y-offset of the A1 hex center dot
     * @param imageWidth width of the board image in pixels
     * @param imageHeight height of the board image in pixels
     * @param terrainNameMap mapping of terrain names to terrain objects
     * @param passboardgridconfig the configuration of the base board before cropping and flipping
     * @param passcropgridconfig the configuration of the hexgrid after cropping and flipping
     * @param isCropping is the map board cropped
     */
     public Map(double hexWidth, double hexHeight, int width, int height, double A1CenterX, double A1CenterY, int imageWidth, int imageHeight, HashMap<String, Terrain> terrainNameMap, String passboardgridconfig, String passcropgridconfig, boolean isCropping){
        this.width = width;
        this.height = height;

        //Set the hex geometry
        this.hexHeight = hexHeight;
        this.hexWidth = hexWidth;
        double checkforabboards=(A1CenterX == BoardArchive.missingValue() ? BoardArchive.GEO_A1_Center.x : A1CenterX);
        boolean isabboard = (checkforabboards == -901);  // added to support cropping of a-b boards

        // set configuration to use (either passboardgridconfig or passcroprgridconfig) based on whether map/board is cropped or not
        String configtouse =  (isCropping ? passcropgridconfig : passboardgridconfig);
        this.A1CenterX = A1CenterX;
        if(configtouse.contains("Normal")) {  // no cropping
            this.A1CenterX = (A1CenterX == BoardArchive.missingValue() ? BoardArchive.GEO_A1_Center.x : A1CenterX);
            this.A1CenterY = (A1CenterY == BoardArchive.missingValue() ? BoardArchive.GEO_A1_Center.y : A1CenterY);
        }
        else if(configtouse.contains("TopleftHalfHeight")) { // hex in A1 position is half height meaning cropped to odd-numbered row (B, D, F OR special board such as DaE)
            this.A1CenterX = (A1CenterX == BoardArchive.missingValue() ? BoardArchive.GEO_A1_Center.x : A1CenterX);
        }
        else if((configtouse.equals("FullHex") || configtouse.equals("FullHexOffset") || configtouse.equals("FullHexEqualRowCount")) && isCropping) {  // first col is full width and A1 position is full height
            this.A1CenterX = this.hexWidth / 2;
            this.A1CenterY = 32.25;
        }
        else if(configtouse.contains("FullHexHalfHeight")) {  // first col is full width and A1 position is half height
            this.A1CenterX=this.hexWidth/2;
        }
        else if(configtouse.contains("LeftHalf")) {   // left board edge is not cropped and so is half width
            this.A1CenterX=0;
        }
        else if(configtouse.contains("FullHexRightHalf")) {   // right board edge is not cropped and so is half width; left edge col is full width
            this.A1CenterX=this.hexWidth/2;
        }
        else if(configtouse.contains("FullHexEqualRowCount")) {
            // ToDo I think DaE is the only LOS board of this type - CHECK
            this.A1CenterX=A1CenterX;
        }

        if (configtouse.contains("HalfHeight") && isCropping) { // && !passcropgridconfig.contains("TopleftHalfHeightEqualRowCount")) { // hex in A1 position is half height meaning odd-numbered row (B, D, F, etc)
            // EqualRowCount handles boards with same hex count in each row of hex grid (geo boards follow 10-11-10-11 pattern due to half hexes)
            this.A1CenterY=0;
        }
        else {
            this.A1CenterY = (A1CenterY == BoardArchive.missingValue() ? BoardArchive.GEO_A1_Center.y : A1CenterY);
        }
        if(configtouse.contains("Offset")) {
            // may be required for certain HASL maps
            //this.A1CenterX= this.A1CenterX +
        }

        this.cropconfiguration = configtouse;

        // initialize
        setTerrain(terrainNameMap);
        gridWidth = imageWidth;
        gridHeight = imageHeight;
        terrainGrid = new char[gridWidth][gridHeight];
        elevationGrid = new byte[gridWidth][gridHeight];

		//create the hexGrid
        //ToDo fix isdwboard
        boolean isdwboard = false;
        createtheHexGrid(isCropping, isabboard, isdwboard);

        // at this point the terrainGrid, elevationGrid and HexGrid are created but hold no los data
	}

    /**
     * This method is called by the current GEO board constructor for VASL and by the LOSGUI constructor
     * it creates an empty hexGrid of the size required by the board
     */
    private Hex [][] createtheHexGrid(boolean isCropping, boolean isabboard, boolean isdwboard) {
        // create the hex grid
        int startcol =0; int startrow =0;
        hexGrid = new Hex[this.width][];
        //ToDo Test for uses of b from a/b boards
        if (this.A1CenterY==32.25 || this.A1CenterY == 32.235 ||this.A1CenterY == -612.75 || this.A1CenterY == 97.1) {   //adding configuration for BFP1 and BFP2 and BFPDW
            for (int col = 0; col < (startcol + this.width); col++) {
                hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                    if (col >= startcol && row >= startrow) {
                        hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, isabboard, isdwboard), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                    for (int row = 0; row < this.height + (col % 2); row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
            }
        }
        else if (this.A1CenterY==0){
            int evencol =0;
            for (int col = 0; col < this.width; col++) {
                evencol = col % 2 == 0 ? 1 : 0;
                hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                for (int row = 0; row < this.height + evencol; row++) {
                    hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, isabboard, isdwboard), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                evencol = col % 2 == 0 ? 1 : 0;
                for (int row = 0; row < this.height + evencol; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }else if (this.A1CenterY==65){
            int evencol=0;
            if(this.cropconfiguration.contains("ROadjustment")){A1CenterY=32.5;}  // Red October special case when cropping
            for (int col = 0; col < this.width; col++) {
                if (this.cropconfiguration.contains("ROadjustment") && !(this.cropconfiguration.contains("EqualRowCount"))) {
                    evencol = col % 2 == 0 ? 0 : 1;
                } else {
                    evencol = 0;
                }
                hexGrid[col] = new Hex[this.height + evencol];
                for (int row = 0; row < this.height; row++) {
                    hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, isabboard, isdwboard), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                for (int row = 0; row < this.height; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }else if (this.A1CenterY==32.0 || this.A1CenterY==35.0){ // || this.A1CenterY == 59.0){  // Hatten special case Singling special case; Brecourt special case; VotG special case
            for (int col = 0; col < this.width; col++) {
                hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                for (int row = 0; row < this.height + (col % 2); row++) {
                    hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, isabboard, isdwboard), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                for (int row = 0; row < this.height + (col % 2); row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        return hexGrid;
    }

    /*
    * this method will only be called if one of the non-standard, LOS-enabled HASL maps is in use (RBv3, RO, DaE, SG)
    * it is used by the VASL constructors only NOT LOSGUI
    */
    private Hex [][] createtheHASLHexGrid(VASLBoard b) {
        // create the hex grid
        //ToDo check for cropping. For 671 these HASL maps are already kicked out if flipped
        //ToDo check need for and use of startcol, startrow
        int startcol =0; int startrow =0;
        hexGrid = new Hex[this.width][];
        if (b.getName().contains("RBv3")){
            if (this.A1CenterY== this.hexHeight / 2) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY==0){
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (b.getName().contains("RO")) {
              if (this.A1CenterY == 0) {  //topleft is half height
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height];  // + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height); row++) { // + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY == this.hexHeight / 2){  //topleft is full height
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if odd
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (b.getName().contains("HT")){
            if (this.A1CenterY== this.hexHeight / 2) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY==0){
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (b.getName().contains("DaE")){ // each col has equal number of rows
            if (this.A1CenterY== this.hexHeight / 2) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height];
                    for (int row = 0; row < (startrow + this.height); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY==0){
                for (int col = 0; col < this.width; col++) {
                    hexGrid[col] = new Hex[this.height];
                    for (int row = 0; row < this.height; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (b.getName().contains("VotG")){ // each col has equal number of rows
            if (this.A1CenterY== this.hexHeight / 2) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY==0){
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (b.getName().contains("SaPF")){ // each col has equal number of rows
            if (this.A1CenterY== this.hexHeight / 2) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY==0){
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (b.getName().contains("SG")){
            if (this.A1CenterY == b.getVASLBoardArchive().getA1CenterY()) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY == b.getVASLBoardArchive().getA1CenterY() - this.hexHeight /2 ){
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHASLHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (b.getName().contains("FB")) {
            if (this.A1CenterY == 0) { // Cropped board
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            } else { // uncropped board
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (b.getName().contains("ER")) {
            if (this.A1CenterY == 0) { // Cropped board
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            } else { // uncropped board
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else {
            return null;
        }

        /*if (this.A1CenterY==32.25 || this.A1CenterY == -612.75 || this.A1CenterY == 97.1) {   //adding configuration for BFP1 and BFP2
            *//*if (this.cropconfiguration.contains("EqualRowCount")) {  //applies to DaE/RO - any other boards?
                for (int col = 0; col < this.width; col++) {
                    hexGrid[col] = new Hex[this.height];
                    for (int row = 0; row < this.height; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, isabboard), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    for (int row = 0; row < this.height; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
            }
            else {*//*
            for (int col = 0; col < (startcol + this.width); col++) {
                hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                    if (col >= startcol && row >= startrow) {
                        //hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, isabboard, isdwboard), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                for (int row = 0; row < this.height + (col % 2); row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
            //    }
        }
        else if (this.A1CenterY==0){
            int evencol =0;
            *//*if (this.cropconfiguration.contains("EqualRowCount")) {  //applies to DaE/RO - any other boards?
                for (int col = 0; col < this.width; col++) {
                    hexGrid[col] = new Hex[this.height];
                    for (int row = 0; row < this.height; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, isabboard), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    for (int row = 0; row < this.height; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
            }
            else {*//*
            for (int col = 0; col < this.width; col++) {
                evencol = col % 2 == 0 ? 1 : 0;
                hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                for (int row = 0; row < this.height + evencol; row++) {
                    //hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, isabboard, isdwboard), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                evencol = col % 2 == 0 ? 1 : 0;
                for (int row = 0; row < this.height + evencol; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
            //}
        }else if (this.A1CenterY==65){
            int evencol=0;
            if(this.cropconfiguration.contains("ROadjustment")){A1CenterY=32.5;}  // Red October special case when cropping
            for (int col = 0; col < this.width; col++) {
                if (this.cropconfiguration.contains("ROadjustment") && !(this.cropconfiguration.contains("EqualRowCount"))) {
                    evencol = col % 2 == 0 ? 0 : 1;
                } else {
                    evencol = 0;
                }
                hexGrid[col] = new Hex[this.height + evencol];
                for (int row = 0; row < this.height; row++) {
                    //hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, isabboard, isdwboard), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                for (int row = 0; row < this.height; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        *//*}else if (this.A1CenterY==34.0 || this.A1CenterY == 59.0){  // Singling special case; Brecourt special case
            for (int col = 0; col < this.width; col++) {
                hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                for (int row = 0; row < this.height + (col % 2); row++) {
                    hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, isabboard), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                for (int row = 0; row < this.height + (col % 2); row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }*//*
        }*/
        return hexGrid;
    }

    //this method will only be called by the map constructor used by LOSDataEditor from within LOSGUI
    // if one of the non-standard, LOS-enabled HASL maps is in use (RBv3, RO, DaE, SG)
    private Hex [][] createtheHASLHexGrid(BoardArchive boardarchive) {
        // create the hex grid
        //ToDo check for cropping. For 671 these HASL maps are already kicked out if flipped
        //ToDo check need for and use of startcol, startrow
        int startcol =0; int startrow =0;
        hexGrid = new Hex[this.width][];
        if (boardarchive.getBoardName().contains("RBv3")){
            if (this.A1CenterY== this.hexHeight / 2) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY==0){
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        } if (boardarchive.getBoardName().contains("RO")) {
            if (this.A1CenterY == 0 || this.A1CenterY == 65) {  //topleft is half height
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height];  // + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height); row++) { // + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY == this.hexHeight / 2){  //topleft is full height
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    //evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height];  // + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (boardarchive.getBoardName().contains("HT")) {
            if (this.A1CenterY == 0) { // Cropped board
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            } else { // uncropped board
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (boardarchive.getBoardName().contains("DaE")){ // each col has equal number of rows
            if (this.A1CenterY== this.hexHeight / 2) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height];
                    for (int row = 0; row < (startrow + this.height); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY==0){
                for (int col = 0; col < this.width; col++) {
                    hexGrid[col] = new Hex[this.height];
                    for (int row = 0; row < this.height; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (boardarchive.getBoardName().contains("VotG")){ // each col has equal number of rows
            if (this.A1CenterY== this.hexHeight / 2) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY==0){
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (boardarchive.getBoardName().contains("SaPF")){ // each col has equal number of rows
            if (this.A1CenterY== this.hexHeight / 2) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY==0){
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (boardarchive.getBoardName().contains("SG")){
            if (this.A1CenterY == boardarchive.getA1CenterY()) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY == boardarchive.getA1CenterY() - this.hexHeight /2 ){
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHASLHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (boardarchive.getBoardName().contains("BRT")){   // each col has equal number of rows
            if (this.A1CenterY== this.hexHeight / 2) {
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height];
                    for (int row = 0; row < (startrow + this.height); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getHASLHexName(col, row, "BRT"), getHASLHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            else if (this.A1CenterY==20){
                for (int col = 0; col < this.width; col++) {
                    hexGrid[col] = new Hex[this.height];
                    for (int row = 0; row < this.height; row++) {
                        hexGrid[col][row] = new Hex(col, row, getHASLHexName(col, row, "BRT"), getHASLHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        } else if (boardarchive.getBoardName().contains("FB")) {
            if (this.A1CenterY == 0) { // Cropped board
                int evencol =0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            } else { // uncropped board
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row- startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        } else if (boardarchive.getBoardName().contains("ER")) {
            if (this.A1CenterY == 0) { // Cropped board
                int evencol = 0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }
            } else { // uncropped board
                for (int col = 0; col < (startcol + this.width); col++) {
                    hexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                    for (int row = 0; row < (startrow + this.height + (col % 2)); row++) {
                        if (col >= startcol && row >= startrow) {
                            hexGrid[col - startcol][row - startrow] = new Hex(col - startcol, row - startrow, getGEOHexName(col, row, false, false), getHexCenterPoint(col - startcol, row - startrow), hexHeight, hexWidth, this, 0, terrainList[0]);
                        }
                    }
                }
            }
            // reset the hex locations to map grid
            for (int col = 0; col < hexGrid.length; col++) {
                for (int row = 0; row < hexGrid[col].length; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else {
            return null;
        }

        return hexGrid;
    }

    private boolean addVolgaPierHindrance(LOSStatus status, LOSResult result) {
        //
        // Special case for Valor of the Guards
        //
        // If currentHex is a Volga Pier (and the LOS crosses the depiction)
        //      AND
        // If sourceHex and targetHex are both water hexes
        //      OR
        // If sourceHex is a Volga Pier hex and targetHex is a water hex
        //      OR
        // If sourceHex is a water hex and targetHex is a Volga Pier hex
        //      THEN
        //  currentHex is a hindrance
        //
        boolean sourceIsWater = status.source.getTerrain().isWaterTerrain();
        boolean targetIsWater = status.target.getTerrain().isWaterTerrain();
        boolean sourceIsPier = status.source.getTerrain().getName().contains("Volga Pier");
        boolean targetIsPier = status.target.getTerrain().getName().contains("Volga Pier");

        if ((sourceIsWater && targetIsWater) || (sourceIsPier && targetIsWater) || (sourceIsWater && targetIsPier)) {
            return addHindranceHex(status, result);
        }

        return false;
    }

    //this is the current constructor for all geo maps (not used by LOSGUI)
    public Map (LinkedList<VASLBoard> vaslboards, double passA1centerx, double passA1centery, HashMap<String, Terrain> terrainNameMap, int passwidthinhexes, int passheightinhexes, Rectangle mapBoundary){
        this.width = passwidthinhexes;
        this.height = passheightinhexes;

        // Use initial board to set geometry
        VASLBoard b = vaslboards.get(0);
        //Set the hex geometry
        this.hexHeight=b.getHexHeight();
        this.hexWidth=b.getHexWidth();
        boolean isbboard = b.getA1CenterX() == -901 ? true : false;  // "b" board test
        boolean isdwboard = b.getA1CenterY() == -612.75 ? true : false;  // "DW" board test
        this.A1CenterX = passA1centerx;
        this.A1CenterY = passA1centery;
        // initialize
        setTerrain(terrainNameMap);
        gridWidth = mapBoundary.width;
        gridHeight = mapBoundary.height;

        terrainGrid = new char[gridWidth][gridHeight];
        elevationGrid = new byte[gridWidth][gridHeight];

        // cropconfiguration needs to be set to enable Hex.setHexFlags
        //ToDo handle all crop options - see if we can remove
        this.cropconfiguration = this.A1CenterX == 0 ? "HalfHexWidth" : "FullHexWidth";
        this.cropconfiguration += this.A1CenterY == 0 ? "LeftHexHalfHeight" : "LeftHexFullHeight";

        //create the hexGrid
        //have a separate loop for non-standard boards
        //Dinant follows standard board layout and so can be treated as geo
        if (b.getName().equals("RBv3") || b.getName().equals("RO") || b.getName().equals("DaE") ||
                 b.getName().equals("SG") || b.getName().equals("VotG") || b.getName().equals("FB") ||
                 b.getName().equals("ER")) { //b.getName().equals("Dinant") ||
            createtheHASLHexGrid(b);
            return;
        }

        createtheHexGrid(b.isCropped(), isbboard, isdwboard);
        // at this point the terrainGrid, elevationGrid and HexGrid are created but hold no los data
    }

    //constructor for HASL and non-standard maps (used by VASL only)
    public Map (LinkedList<VASLBoard> vaslboards, double passA1centerx, double passA1centery, HashMap<String, Terrain> terrainNameMap, int passwidthinhexes, int passheightinhexes, Rectangle mapBoundary, boolean haslnongeo){
        this.width = passwidthinhexes;
        this.height = passheightinhexes;

        // Use initial board to set geometry
        VASLBoard b = vaslboards.get(0);
        //Set the hex geometry
        this.hexHeight=b.getHexHeight();
        this.hexWidth=b.getHexWidth();
        this.A1CenterX = passA1centerx;
        this.A1CenterY = passA1centery;
        // initialize
        setTerrain(terrainNameMap);
        gridWidth = mapBoundary.width;
        gridHeight = mapBoundary.height;

        if (!haslnongeo) {return;}

        terrainGrid = new char[gridWidth][gridHeight];
        elevationGrid = new byte[gridWidth][gridHeight];

        // cropconfiguration needs to be set to enable Hex.setHexFlags
        //ToDo handle all crop options - see if we can remove
        this.cropconfiguration = this.A1CenterX == 0 ? "HalfHexWidth" : "FullHexWidth";
        this.cropconfiguration += (this.A1CenterY == 0) || (this.A1CenterY == b.getA1CenterY() - (hexHeight /2)) ? "LeftHexHalfHeight" : "LeftHexFullHeight";

        //create the hexGrid
        //have a separate loop for non-standard boards
        //Dinant follows standard board layout and so can be treated as geo
        if (b.getName().equals("RBv3") || b.getName().equals("RO") || b.getName().equals("DaE") ||
                b.getName().equals("SG") || b.getName().equals("HT") || b.getName().equals("VotG") ||
                b.getName().equals("SaPF") || b.getName().equals("FB") || b.getName().equals("ER")) {
            createtheHASLHexGrid(b);
        }
        // at this point the terrainGrid, elevationGrid and HexGrid are created but hold no los data
    }

    //new constructor for HASL and non-standard maps called ONLY by LOSDataEditor in LOSGUI
    public Map (BoardArchive boardarchive, double passA1centerx, double passA1centery, HashMap<String, Terrain> terrainNameMap, int passwidthinhexes, int passheightinhexes, Rectangle mapBoundary){

        this.width = passwidthinhexes;
        this.height = passheightinhexes;

        //Set the hex geometry
        this.hexHeight= boardarchive.getHexHeight();
        this.hexWidth=boardarchive.getHexWidth();
        this.A1CenterX = passA1centerx;
        this.A1CenterY = passA1centery;
        // initialize
        setTerrain(terrainNameMap);
        gridWidth = mapBoundary.width;
        gridHeight = mapBoundary.height;

        terrainGrid = new char[gridWidth][gridHeight];
        elevationGrid = new byte[gridWidth][gridHeight];

        // cropconfiguration needs to be set to enable Hex.setHexFlags
        //ToDo handle all crop options - see if we can remove
        this.cropconfiguration = this.A1CenterX == 0 ? "HalfHexWidth" : "FullHexWidth";
        this.cropconfiguration += (this.A1CenterY == 0) || (this.A1CenterY == boardarchive.getA1CenterY() - (hexHeight /2)) ? "LeftHexHalfHeight" : "LeftHexFullHeight";

        //create the hexGrid
        //have a separate loop for non-standard boards
        //Dinant follows standard board layout and so can be treated as geo
        if (boardarchive.getBoardName().equals("RBv3") || boardarchive.getBoardName().equals("RO") || boardarchive.getBoardName().equals("DaE") ||
                boardarchive.getBoardName().equals("SG") || boardarchive.getBoardName().equals("HT") || boardarchive.getBoardName().equals("VotG") ||
                boardarchive.getBoardName().equals("SaPF") || boardarchive.getBoardName().equals("BRT") || boardarchive.getBoardName().equals("FB") ||
                boardarchive.getBoardName().equals("ER")) {

            createtheHASLHexGrid(boardarchive);
        }
        // at this point the terrainGrid, elevationGrid and HexGrid are created but hold no los data
    }

    /**
     * Finds the center point of a hex in the hexgrid of a geometric board
     * NOTE - does NOT handle arbitrary relationships between the hex grid and the image
     *        Assumes [0][0] is the upper left hex on the map
     * @param col the hex column (0 = the first column in the grid)
     * @param row the hex row (0 = the first row in the column)
     * @return the hex center point
     */
    public Point2D.Double getHexCenterPoint(int col, int row) {

        // some columns will be offset half a hex toward the top of the map; A1CenterY value determines if it is the odd or even columns
        // A1CenterY=0 means that top left hex is half height ( col 0 = even column) - if A1CenterY=65 then top left hex is half height and is A0 (eg RO map)
        // if the A1 x offset is negative (e.g. boards 1b+), assume it's zero

        // addded to support unlimited cropping
        int evencol=0;
        Point2D.Double p = new Point2D.Double();
        if (A1CenterY==0) {
            evencol = col % 2 == 0 ? 1 : 0;
            p = new Point2D.Double(
                    (A1CenterX < 0.0 ? 0.0 : A1CenterX) + hexWidth * (double) col,
                    hexHeight/2.0 + hexHeight * (double) row - hexHeight/2.0 * evencol ); //(double) (col%2)
        }
        else if (A1CenterY==65) {

            p = new Point2D.Double(
                    (A1CenterX < 0.0 ? 0.0 : A1CenterX) + hexWidth * (double) col,
                    hexHeight * (double) row + hexHeight/2.0 * (double) (col%2));
        }
        else {
            p = new Point2D.Double(
                (A1CenterX < 0.0 ? 0.0 : A1CenterX) + hexWidth * (double) col,
                (A1CenterY < 0.0 ? hexHeight/2.0 : A1CenterY) + hexHeight * (double) row - hexHeight/2.0 * (double) (col%2));
        }
        if (p.getX() >= getGridWidth()) {p.x = getGridWidth() - 1;}
        return p;
    }

    public Point2D.Double getHASLHexCenterPoint(int col, int row) {

        // some columns will be offset half a hex toward the top of the map; A1CenterY value determines if it is the odd or even columns
        // A1CenterY=0 means that top left hex is half height ( col 0 = even column) - if A1CenterY=65 then top left hex is half height and is A0 (eg RO map)
        // if the A1 x offset is negative (e.g. boards 1b+), assume it's zero

        // addded to support unlimited cropping
        int evencol=0;
        Point2D.Double p = new Point2D.Double();
        if (A1CenterY==0) {
            evencol = col % 2 == 0 ? 1 : 0;
            p = new Point2D.Double(
                    (A1CenterX < 0.0 ? 0.0 : A1CenterX) + hexWidth * (double) col,
                    hexHeight/2.0 + hexHeight * (double) row - hexHeight/2.0 * evencol ); //(double) (col%2)
        }
        else if (A1CenterY==65) {

            p = new Point2D.Double(
                    (A1CenterX < 0.0 ? 0.0 : A1CenterX) + hexWidth * (double) col,
                    hexHeight * (double) row + hexHeight/2.0 * (double) (col%2));
        }
        else if (A1CenterY == 1.875) {  //Singling map topleft hex is half height
            evencol = col % 2 == 0 ? 1 : 0;
            p = new Point2D.Double(
                    (A1CenterX < 0.0 ? 0.0 : A1CenterX) + hexWidth * (double) col,
                    hexHeight/2.0 + (hexHeight * (double) row) - (hexHeight/2.0 * evencol) +A1CenterY );

        }
        else if (A1CenterY == 20) {  //BRT map topleft hex is half height
            evencol = col % 2 == 0 ? 1 : 0;
            p = new Point2D.Double(
                    (A1CenterX < 0.0 ? 0.0 : A1CenterX) + hexWidth * (double) col,
                    hexHeight/2.0 + (hexHeight * (double) row) - (hexHeight/2.0 * evencol) +A1CenterY );

        }
        else {
            p = new Point2D.Double(
                    (A1CenterX < 0.0 ? 0.0 : A1CenterX) + hexWidth * (double) col,
                    (A1CenterY < 0.0 ? hexHeight/2.0 : A1CenterY) + hexHeight * (double) row - hexHeight/2.0 * (double) (col%2));
        }
        if (p.getX() >= getGridWidth()) {p.x = getGridWidth() - 1;}
        return p;
    }

    /**
     * Find the hex name for a hex on a board
     * By convention the columns are A-Z, then AA-ZZ, then AAA-ZZZ for max of 26*3 columns
     * Row number can be any integer
     * NOTE - does NOT handle arbitrary negative offsets for A1 - assumes offsets < 0 are for boards 1b - 22b, etc.
     * @param col the hex column (0 = the first column in the grid)
     * @param row the hex row (0 = the first row in the column)
     * @return the hex name. If invalid the empty string is returned
     */
    public String getGEOHexName(int col, int row, boolean isbboard, boolean isdwboard) {

        char c;
        String name = "";

        // isbboard implies boards 1b-26b
        if(isbboard) {

            if (col < 10) {
                c = (char) ((int) 'Q' + col);
                name += c;
            }
            else {
                c = (char) ((int) 'A' + (col - 10)%26);
                name += c;
                name += c;
            }
        }
        else {
            c = (char) ((int) 'A' + col%26);
            name += c;

            for (int x = 0; x < col/26; x++) {
                name += c;
            }
        }
        if (isdwboard) {row += 10;}
        // add row as suffix - even cols (e.g. A = 0) will start with 1; odd cols will start with zero
        int rowOffset = A1CenterY < 0.0 ? (int) (-A1CenterY / hexHeight) + 1 : 0;
        if (A1CenterY == 65) {
            return name + (row + rowOffset);
        } else {
            //if (A1CenterY == 32.5 && getMapConfiguration().contains("ROadjustment")) {
            //    return name + (row + rowOffset);
            //} else {
            return name + (row + rowOffset + (col % 2 == 0 ? 1 : 0));
            //}
        }

    }


    /**
     * Find the hex name for a hex on a board
     * By convention the columns are A-Z, then AA-ZZ, then AAA-ZZZ for max of 26*3 columns
     * Row number can be any integer
     * NOTE - does NOT handle arbitrary negative offsets for A1 - assumes offsets < 0 are for boards 1b - 22b, etc.
     * @param col the hex column (0 = the first column in the grid)
     * @param row the hex row (0 = the first row in the column)
     * @return the hex name. If invalid the empty string is returned
     */
    public String getHASLHexName(int col, int row, ASLBoard board) {

        //get col name
        char c;
        String name = "";
        c = (char) ((int) 'A' + col%26);
        name += c;
        for (int x = 0; x < col/26; x++) {
            name += c;
        }

        // add row as suffix
        if(!board.getName().contains("RO")) {
            int rowadj = col % 2 == 0 ? 1 : 0;
            row = row + rowadj;
        }
        else {
            final Rectangle croppedBounds = board.getCropBounds();
            if (!(croppedBounds.y == 0)) {
                if (col % 2 == 0){row +=1;}
            }
        }
        return name + row;
        /*int rowOffset = A1CenterY < 0.0 ? (int) (-A1CenterY / hexHeight) + 1 : 0;
        if (A1CenterY == 65) {
            return name + (row + rowOffset);
        } else {
            //if (A1CenterY == 32.5 && getMapConfiguration().contains("ROadjustment")) {
            //    return name + (row + rowOffset);
            //} else {
            return name + (row + rowOffset + (col % 2 == 0 ? 1 : 0));
            //}
        }*/

    }

    /**
     * this is used from within LOSGUI only
     */
    public String getHASLHexName(int col, int row, String mapname) {

        //get col name
        char c;
        String name = "";
        c = (char) ((int) 'A' + col%26);
        name += c;
        for (int x = 0; x < col/26; x++) {
            name += c;
        }

        // add row as suffix
        // handle special board configurations
        if(mapname.contains("BRT")){
            int rowadj = col % 2 == 0 ? 0 : 1;
            row = row + rowadj;
        }
        else if(!mapname.contains("RO")) {
            int rowadj = col % 2 == 0 ? 1 : 0;
            row = row + rowadj;
        }
        else {
            if (col % 2 == 0){row +=1;}
        }
        return name + row;
    }


    /**
     * Constructs a new <code>Map</code> as a standard geomorphic map board (10 x 33 hexes)
     * @param w the width of the map in hexes
     * @param h the height of the map in hexes
     */
    //ToDo find useages and rework to confirm to new crop/flip apporach - it may well be already the one used by new methods
    // one useage is in LOSGUI when opening a non-Geo Board - LOSEditorJComponent.getLOSData();
    public Map(int w, int h, HashMap<String, Terrain> terrainNameMap, String passboardgridconfig, String passgridconfig, boolean isCropping) {
        //DR added four variables to pass in hexWidth and hexHeight, grid configuration and cropping flag
        this(BoardArchive.GEO_HEX_WIDTH, BoardArchive.GEO_HEX_HEIGHT, w, h, BoardArchive.GEO_A1_Center.x, BoardArchive.GEO_A1_Center.y, (int) BoardArchive.GEO_IMAGE_WIDTH, (int) BoardArchive.GEO_IMAGE_HEIGHT, terrainNameMap, passboardgridconfig, passgridconfig, isCropping);

    }

    /**
     * @return the hex width
     */
    public double getHexWidth() {
        return hexWidth;
    }

    /**
     * @return the hex height
     */
    public double getHexHeight() {
        return hexHeight;
    }

    /**
     * Returns the <code>Terrain</code> type code for the pixel at row, col of
     * the map image.
     * @param row the row coordinate
     * @param col the col coordinate
     * @return  the terrain type code at (row, col)
     */
    public int getGridTerrainCode(int row, int col) {

        return (int) terrainGrid[row][col];
    }

    /**
     * Returns the <code>Terrain</code> for the pixel at row, col of the map image.
     * @param row the row coordinate
     * @param col the col coordinate
     * @return <code>Terrain</code> the terrain type at (row, col) if on board, otherwise null
     */
    public Terrain getGridTerrain(int row, int col) {

        if (onMap(row, col)) {

            return terrainList[(int) terrainGrid[row][col]];
        }
        return null;
    }

    /**
     * Sets the terrain code for the pixel at row, col of the map image.
     * @param terrainCode the <code>Terrain </code> code
     * @param row the row coordinate
     * @param col the col coordinate
     */
    public void setGridTerrainCode(int terrainCode, int row, int col) {

        terrainGrid[row][col] = (char) terrainCode;
    }

    // determine whether to use terrain code from overlay or terrain code from map (due to preserve elevation option)

    /**
     * Returns the ground level for the pixel at row, col of the map image.
     * @param row the row coordinate
     * @param col the col coordinate
     * @return the ground level at (row, col) or 0 if not on map
     */
    public int getGridElevation(int row, int col) {

        if (onMap(row, col)) {
            return (int) elevationGrid[row][col];
        }
        return 0;
    }

    /**
     * Set the elevation of the point at row, col
     * @param elevation the new elevation
     * @param row the row coordinate
     * @param col the col coordinate
     */
    public void setGridElevation(int elevation, int row, int col) {

        elevationGrid[row][col] = (byte) elevation;

    }

    /**
     * Sets the hex grid to conform with the terrain and elevation grids
     */
    public void resetHexTerrain(){

        // step through each hex and reset the terrain.
        // EqualRowCount applies only to DaE map - ?
        // ToDo check this - plus should A1CenterY will never be 65, 64.47 maybe?
        // plus should resetTerrain params be different?
        /*if(getMapConfiguration().contains("EqualRowCount") || getA1CenterY()==65){
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) { // no extra hex for boards where each col has same number of rows (eg DaE, RO)
                    getHex(x, y).resetTerrain(0,0);
                }
            }
        } else {
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < getHexGrid()[x].length; y++) { // add 1 hex if odd
                    getHex(x, y).resetTerrain(0,0);
                }
            }
        }*/

        for (int col = 0; col < getHexGrid().length; col++) {
            for (int row = 0; row < getHexGrid()[col].length; row++) {
                getHex(col,row).resetTerrain();
            }
        }
        // recreate the hillocks
        buildHillocks();
    }

    /**
     * Returns the width of the map in hexes.
     * @return the map width in hexes
     */
    public int getWidth() {
        return width;
    }

    /** Returns the height of the map in hexes for the even hex columns.
     * @return the map height in hexes
     */
    public int getHeight() {
        return height;
    }

    /**
     * Returns the width of the map grid.
     * @return the width of the map grid
     */
    public int getGridWidth() {
        return gridWidth;
    }

    /**
     * Returns the height of the map grid.
     * @return the height of the map grid.
     */
    public int getGridHeight() {
        return gridHeight;
    }

    public double getA1CenterX() { return A1CenterX;}

    public double getA1CenterY() { return A1CenterY;}


    /**
     * Return the <code>Terrain</code> type for the given terrain code.
     * @param t terrain code defined in the <code>Terrain</code> class
     * @return <code>Terrain</code> type.
     */
    public Terrain getTerrain(int t) {

        return terrainList[t];
    }

    /**
     * Return the <code>Terrain</code> type for the given terrain name.
     * @param terrainName the terrain name
     * @return <code>Terrain</code> type.
     */
    public Terrain getTerrain(String terrainName) {

        return terrainNameMap.get(terrainName);
    }

    /**
     * Get the <code>Hex</code> at hex grid location (col, row)
     * @param col hex column ('A' is 0)
     * @param row offset of hex in column (first hex in column is 0)
     * @return the <code>Hex</code> at (col, row)
     */
    public Hex getHex(int col, int row) {

        return hexGrid[col][row];
    }

    /**
     * Get a <code>Hex</code> by name
     * @param name hex name
     * @return the <code>Hex</code> at (col, row)
     */
    public Hex getHex(String name) {

        for (int col = 0; col < hexGrid.length; col++) {
            for (int row = 0; row < hexGrid[col].length; row++) {

                Hex hex = getHex(col, row);

                if (hex.getName().equalsIgnoreCase(name)) {

                    return hex;
                }
            }
        }

        return null;
    }
    // this version of the method is used by the OBA window to add an OBO location to the losdata
    public Hex getHex(String name, ASLMap aslmap) {

        for (int col = 0; col < hexGrid.length; col++) {
            for (int row = 0; row < hexGrid[col].length; row++) {

                Hex hex = getHex(col, row);
                Point p = new Point( (int)hex.getHexCenter().x + (int)aslmap.getEdgeBuffer().getWidth(),(int) hex.getHexCenter().y + (int)aslmap.getEdgeBuffer().getHeight() );
                Board b = aslmap.findBoard(p);
                if (b != null) {
                    String hexname = b.getLocalizedName() + hex.getName();
                    if (hexname.equalsIgnoreCase(name)) {
                        return hex;
                    }
                }

            }
        }

        return null;
    }

    /**
     * Get the hex grid. Needed when iterating through all hexes
     */
    public Hex[][] getHexGrid(){

        return hexGrid;
    }

    /**
     * Determines if the hex at (col, row) in the hex grid is on the map
     * @param col hex column ('A' is 0)
     * @param row offset of hex in column (first hex in column is 0)
     * @return true if on map, otherwise false
     */
    public boolean hexOnMap(int col, int row) {
        return col >= 0 && col < hexGrid.length && row >= 0 && row < hexGrid[col].length;
    }

    /**
     * Find an adjacent hex.
     * @param h starting hex
     * @param hexside hexside shared with the adjacent hex. 0-5 where 0 is top of hex, continuing clockwise through 5
     * @return adjacent hex, null if hex is not on the map
     */
    public Hex getAdjacentHex(Hex h, int hexside) {
        //ToDo confirm all useages of cropconfiguration - should they be replaced
        if(hexside > 5) {
            return null;
        }

        int col = h.getColumnNumber();
        int row = h.getRowNumber();
        boolean colIsEven = (col % 2 == 0);

        //noinspection SwitchStatementWithoutDefaultBranch

        // added cropconfigurations - will effect calculation of adjacent hex
        if((this.cropconfiguration.contains("LeftHexFullHeight") && this.getA1CenterY()!=65)) {
            switch (hexside) {
                case 0:
                    row -= 1;
                    break;
                case 1:
                    col += 1;
                    row += colIsEven ? 0 : -1;
                    break;
                case 2:
                    col += 1;
                    row += colIsEven ? 1 : 0;
                    break;
                case 3:
                    row += 1;
                    break;
                case 4:
                    col -= 1;
                    row += colIsEven ? 1 : 0;
                    break;
                case 5:
                    col -= 1;
                    row += colIsEven ? 0 : -1;
                    break;
            }
        }
        else if(this.cropconfiguration.contains("HalfHeight") || this.getA1CenterY()==65) {
            switch (hexside) {
                case 0:
                    row -= 1;
                    break;
                case 1:
                    col += 1;
                    row += colIsEven ? -1 : 0;
                    break;
                case 2:
                    col += 1;
                    row += colIsEven ? 0 : 1;
                    break;
                case 3:
                    row += 1;
                    break;
                case 4:
                    col -= 1;
                    row += colIsEven ? 0 : 1;
                    break;
                case 5:
                    col -= 1;
                    row += colIsEven ? -1 : 0;
                    break;
            }
        }

        if (hexOnMap(col, row)) {
            return getHex(col, row);
        }
        else {
            return null;
        }
    }

    public String [] getAllHexesInRadiusOf(Hex originHex, double arrayradius) {
        int maxhexes = (int) ((arrayradius / 2) * (1 + arrayradius) * 6) + 1;
        Hex startHex;
        int x = 0;
        String[] hexes = new String[maxhexes];
        hexes[x] = originHex.getName();
        // recursive loop
        for (String hexname : hexes) {
            startHex = getHex(hexname);
            String[] adjacentHexes = getAllAdjacentHexes(startHex);
            List hexesList = Arrays.asList(hexes);
            for (String adjhexname : adjacentHexes) {
                if (!adjhexname.equalsIgnoreCase("offboard")) {  //handle missing hexes
                    if (!hexesList.contains(adjhexname) && (range(getHex(adjhexname), originHex, getMapConfiguration()) <= arrayradius)) {
                        x += 1;
                        hexes[x] = adjhexname;
                    }
                }
            }
        }
        return hexes;
    }
    /**
     * Finds the hex that contains a point
     * @param x the x coordinate
     * @param y the y coordinate
     * @return the Hex containing the point
     */
    public Hex gridToHex(int x, int y) {

        // ensure the point is on the map
        if(!onMap(x, y)) {
            return null;
        }
        try {
            // DR added -A1CenterX to handle x offset on HASL maps
            // also trapped all errors in finding a column and row; return null rather than break
            int z = (int) ((x - (A1CenterX < 0.0 ? 0 : A1CenterX)) / (hexWidth / 3.0));
            int row;
            int col;

            // in "grey area" between columns?
            if ((z - 1) % 3 == 0) {

                col = (int) Math.ceil(((double) z - 1.0) / 3.0);
                if(this.A1CenterY==0) {
                    row = (int) ((col % 2 == 0) ?  ((double) y + hexHeight / 2.0) / hexHeight : (double) y / hexHeight);
                }
                else {
                    row = (int) ((col % 2 == 0) ? (double) y / hexHeight
                        : ((double) y + hexHeight / 2.0) / hexHeight);
                }
                if (hexGrid[col][row].contains(x, y)) {
                    return hexGrid[col][row];
                }

                // DR implemented new approach to handle various crop and flip configurations
                // simply looks at possible hexes and uses the one that contains the point
                if (col < hexGrid.length && row-1 >=0 && row-1 < hexGrid[col].length) {
                    if(hexGrid[col][row-1].contains(x, y)) {
                        return hexGrid[col][row - 1];
                    }
                }
                if (col < hexGrid.length && row+1 < hexGrid[col].length) {
                    if(hexGrid[col][row+1].contains(x, y)) {
                        return hexGrid[col][row + 1];
                    }
                }
                if (col+1 < hexGrid.length && row < hexGrid[col+1].length) {
                    if(hexGrid[col+1][row].contains(x, y)) {
                        return hexGrid[col + 1][row];
                    }
                }
                if (col+1 < hexGrid.length && row-1 >=0 && row-1 < hexGrid[col+1].length) {
                    if(hexGrid[col+1][row-1].contains(x, y)) {
                        return hexGrid[col + 1][row - 1];
                    }
                }
                if (col+1 < hexGrid.length && row+1 < hexGrid[col+1].length) {
                    if(hexGrid[col+1][row+1].contains(x, y)) {
                        return hexGrid[col + 1][row + 1];
                    }
                }
                if (col-1 >=0 && row < hexGrid[col-1].length) {
                    if(hexGrid[col-1][row].contains(x, y)) {
                        return hexGrid[col - 1][row];
                    }
                }
                if (col-1 >=0 && row-1 >=0 && row-1 < hexGrid[col-1].length) {
                    if(hexGrid[col-1][row -1].contains(x, y)) {
                        return hexGrid[col - 1][row - 1];
                    }
                }
                if (col-1>=0 && row + 1 < hexGrid[col-1].length) {
                    if(hexGrid[col-1][row+1].contains(x, y)) {
                        return hexGrid[col - 1][row + 1];
                    }
                }

                else if (col % 2 == 0 && (this.cropconfiguration.contains("Normal") || this.cropconfiguration.equals("FullHex"))) {
                    try {
                        if (col+1 < hexGrid.length && row+1 < hexGrid[col+1].length) {
                            if (hexGrid[col + 1][row + 1].contains(x, y)) {
                                return hexGrid[col + 1][row + 1];
                            } else {
                                if (row < hexGrid[col+1].length) {
                                    if (hexGrid[col + 1][row].contains(x, y)) {
                                        return hexGrid[col + 1][row];
                                    } else {
                                        return null;
                                    }
                                }
                            }
                        }
                    }
                    catch (Exception e) {
                        if (col + 1 < hexGrid.length && row < hexGrid[col+1].length) {
                            if (hexGrid[col + 1][row].contains(x, y)) {
                                return hexGrid[col + 1][row];
                            } else {
                                return null;
                            }
                        }
                    }
                }
                else {
                    if (col+1 < hexGrid.length && row-1 >=0 && row-1 < hexGrid[col+1].length) {
                        if ((row - 1 >= 0 && hexGrid[col + 1][row - 1].contains(x, y)) || (row == height)) {
                            return hexGrid[col + 1][row - 1];
                        }
                        else {
                            if (row < hexGrid[col+1].length) {
                                if (hexGrid[col + 1][row].contains(x, y)) {
                                    return hexGrid[col + 1][row];
                                }
                            }
                            else {
                                return null;
                            }
                        }
                    }

                }
                if (hexGrid[col][row].containsExtended(x, y)) {
                    return hexGrid[col][row];
                }
            }
            else {
                col = (int) Math.ceil((double) z / 3.0);
                if (this.A1CenterY == 0 || this.A1CenterY==65) {
                    row = (int) ((col % 2 == 0) ? ((double) y + hexHeight / 2.0) / hexHeight : (double) y / hexHeight);
                    return hexGrid[col][row];
                } else {
                    row = (int) ((col % 2 == 0) ? (double) y / hexHeight
                            : ((double) y + hexHeight / 2.0) / hexHeight);
                    return hexGrid[col][row];
                }
            }
            // return null on any error
        }
        catch (Exception e) {
            return null;
        }
        // new test, since point is on map, use extended border

        return null;
    }

    /**
     * Returns the range between two hexes.
     * @param source source hex
     * @param target "target" hex
     * @return the range
     */
    public static int range(Hex source, Hex target, String mapconfig) {

        int dirX = target.getColumnNumber() > source.getColumnNumber() ? 1 : -1;
        int dirY = target.getRowNumber() > source.getRowNumber() ? 1 : -1;

        int rng = 0;

        int currentRow = source.getRowNumber();
        int currentCol = source.getColumnNumber();
        if (mapconfig.contains("LeftHexFullHeight")){
            // step through each row, adjusting the current row as necessary
            while (currentCol != target.getColumnNumber()) {

                // adjust the row as we step through the columns
                if ((currentRow != target.getRowNumber()) &&
                        ((currentCol % 2 == 0 && dirY == 1) ||
                                (currentCol % 2 == 1 && dirY == -1))) {

                    currentRow += dirY;
                }

                currentCol += dirX;
                rng += 1;
            }

            // we're in the target col: if not in target hex, compute distance
            if (currentRow != target.getRowNumber()) {

                rng += Math.abs(target.getRowNumber() - currentRow);
            }

            return rng;
        } else if (mapconfig.contains("HalfHeight")) {
            // step through each row, adjusting the current row as necessary
            while (currentCol != target.getColumnNumber()) {

                // adjust the row as we step through the columns
                if ((currentRow != target.getRowNumber()) &&
                        ((currentCol % 2 == 1 && dirY == 1) ||
                                (currentCol % 2 == 0 && dirY == -1))) {

                    currentRow += dirY;
                }

                currentCol += dirX;
                rng += 1;
            }

            // we're in the target col: if not in target hex, compute distance
            if (currentRow != target.getRowNumber()) {

                rng += Math.abs(target.getRowNumber() - currentRow);
            }

            return rng;
        }
        return rng;  //  returns 0 rather than null/break
    }

    /**
     * Determines if a line-of-sight exists between two locations. The auxiliary LOS points are used for
     * bypass locations. Standard LOS is drawn to the counterclockwise-most hexspine on the bypassed hexside. The
     * auxillary LOS point is the clockwise-most hexspine on the bypassed hexside.
     * @param source source location
     * @param useAuxSourceLOSPoint use auxiliary bypass aiming point for source location
     * @param target "target" location
     * @param useAuxTargetLOSPoint use auxiliary bypass aiming point for target location
     * @param result <code>LOSResult</code> that will contain all of the LOS information
     * @param vaslgameinterface <code>Scenario</code> that contains scenario-dependent LOS information
     * @param illumgunflash <code>Scenario</code> that contains scenario-dependent Night LOS information
     */
    public void LOS(Location source, boolean useAuxSourceLOSPoint, Location target, boolean useAuxTargetLOSPoint, LOSResult result, VASLGameInterface vaslgameinterface, IllumGunFlash illumgunflash) {

        // initialize the results
        result.reset();
        result.setSourceLocation(source);
        result.setTargetLocation(target);

        // in the same location?
        if (source.equals(target)) {

            result.setRange(0);
            return;
        }

        LOSStatus status = new LOSStatus(source, useAuxSourceLOSPoint, target, useAuxTargetLOSPoint, result, vaslgameinterface, illumgunflash);

        // check same hex rules
        if(checkSameHexSmokeRule(status, result)) {
            return;
        }
        if (checkSameHexRule(status, result)) {
            return;
        }

        // step through each column
        status.currentCol = status.sourceX;
        for (int col = 0; col < status.numCols; col++) {

            // set row variables
            status.currentRow = (int) status.enter;
            int numRows = Math.abs((int) status.exit - (int) status.enter) + 1;

            // step through the current row
            for (int row = 0; row < numRows; row++) {

                // reset variables
                //status.ignoreGroundLevelHex = null;

                status.currentTerrain = getGridTerrain(status.currentCol, status.currentRow);
                status.groundLevel = getGridElevation(status.currentCol, status.currentRow);

                // temp hex is the hex the LOS point is in
                if (status.sourceHex.getExtendedHexBorder().contains(status.currentCol, status.currentRow)) {

                    status.tempHex = status.sourceHex;
                }
                else if (status.targetHex.getExtendedHexBorder().contains(status.currentCol, status.currentRow)) {

                    status.tempHex = status.targetHex;
                }
                else {

                    status.tempHex = gridToHex(status.currentCol, status.currentRow);
                }
                if(status.tempHex==null){
                    return;
                }

                // LOS leaves the source building?
                if (!status.LOSLeavesBuilding) {
                    if (status.currentTerrain != null) {
                        if (!status.currentTerrain.isBuilding()) {
                            status.LOSLeavesBuilding = true;
                        }
                    }
                }

                // If LOS is on a hexside fetch the two adjacent hexes
                AdjacentHexes adjacentHexes = null;
                if(status.LOSisHorizontal || status.LOSis60Degree) {

                    adjacentHexes = getAdjacentHexes(status, status.tempHex);
                }

                // check the LOS rules for this point and return if blocked
                if(adjacentHexes == null){
                    // check is LOS is along a top or bottom edge of the map (not a board)
                    if((status.currentRow ==0 || status.currentRow +1 == getGridHeight()) && status.tempHex.getExtendedHexBorder().contains(status.currentCol, status.currentRow)){
                        if(checkLOSOnHexsideRule(result, status, status.tempHex)) {
                            return;
                        }
                    }

                    if (applyLOSRules(status, result)) {
                        return;
                    }
                }
                else {

                    // for LOS on hexside need to check both hexes
                    if(adjacentHexes.getTop() != null && adjacentHexes.getTop().getExtendedHexBorder().contains(status.currentCol, status.currentRow)) {
                        if(checkLOSOnHexsideRule(result, status, adjacentHexes.getTop())) {
                            return;
                        }
                    }
                    if(adjacentHexes.getBottom() != null && adjacentHexes.getBottom().getExtendedHexBorder().contains(status.currentCol, status.currentRow)) {
                        if(checkLOSOnHexsideRule(result, status, adjacentHexes.getBottom())) {
                            return;
                        }
                    }
                }

                // next row
                status.currentRow += status.rowDir;
            }

            // adjust variables for next column
            status.enter = status.exit;
            status.currentCol += status.colDir;

            // adjust variables for last column
            if (col + 1 == status.numCols) {
                status.exit = (double)status.targetY;
            }
            else {
                status.exit += status.deltaY;
            }
        }

        // set continuous slope result
        result.setContinuousSlope(status.continuousSlope);
    }

    /**
     * Check one of the hexes when LOS is on a hexside
     * @param result the LOS result
     * @param status the LOS status
     * @param hex the hex to check
     * @return true if LOS is blocked
     */
    protected boolean checkLOSOnHexsideRule (LOSResult result, LOSStatus status, Hex hex) {

        status.tempHex = hex;

        // we can ignore source/target hex for this rule
        if(hex.equals(status.sourceHex) || hex.equals(status.targetHex)) {
            return false;
        }

        // force check of hexside terrain for hexes with inherent terrain
        // (e.g. for case where orchard hex has wall)
        else if(status.currentTerrain.isHexsideTerrain() && hex.getCenterLocation().getTerrain().isInherentTerrain()) {
            if (applyLOSRules(status, result)) {
                return true;
            }
        }

        // ensure inherent terrain is not missed
        if(status.tempHex.getCenterLocation().getTerrain().isInherentTerrain()) {

            // special case for PTO and water along hexside
            if(!(("Dense Jungle".equals(status.tempHex.getCenterLocation().getTerrain().getName()) ||
                    "Bamboo".equals(status.tempHex.getCenterLocation().getTerrain().getName())) &&
                    status.currentTerrain.getLOSCategory() == Terrain.LOSCategories.WATER))
            {
                status.currentTerrain = status.tempHex.getCenterLocation().getTerrain();
            }
        }

        // ensure partialorchard is not missed
        Terrain checkhexside;
        int hexside=status.tempHex.getLocationHexside(status.tempHex.getNearestLocation(status.currentCol, status.currentRow));
        if (hexside !=-1) {  //hexside =-1 when location is hex center and not a hexside location
            boolean[] partialorchards = new boolean[6];
            partialorchards = status.tempHex.getPartialOrchards();
            if (partialorchards[hexside]) {
                checkhexside = status.tempHex.getHexsideTerrain(hexside);
                if (checkhexside != null) {
                    // if Terrain is Partial Orchard then check if blocks/hinders LOS
                    if (checkhexside.isHexsideTerrain() && checkhexside.getName().contains(PARTIALORCHARD)) {
                        status.currentTerrain = checkhexside;
                    }
                }
            }
        }
        return applyLOSRules(status, result);
    }

    /**
     * A simple class that encapsulates two adjacent hexes.
     */
    protected static class AdjacentHexes {
        private Hex top;
        private Hex bottom = null;

        public AdjacentHexes(Hex top, Hex bottom) {
            this.top = top;
            this.bottom = bottom;
        }

        /**
         * @return the top-most hex (i.e. has the lower row number)
         */
        public Hex getTop(){
            return top;
        }

        /**
         * @return the bottom-most hex (i.e. has the higher row number)
         */
        public Hex getBottom(){
            return bottom;
        }
    }

    /**
     * Finds the two hexes at a given range touched by a LOS traced along a hexside
     * @param status the LOS status
     * @param rangeHex the range from the source hex
     * @return the two adjacent hexes - null if LOS not on a hexside
     */
    protected AdjacentHexes getAdjacentHexes(LOSStatus status, Hex rangeHex) {

        Hex sourceHex = status.source.getHex();

        // ensure we're truly on a hexside
        if(status.sourceHex.getExtendedHexBorder().contains(status.currentCol, status.currentRow) ||
                status.targetHex.getExtendedHexBorder().contains(status.currentCol, status.currentRow) ||
          (status.source.getHex().getCenterLocation().equals(status.source) &&  range(sourceHex, rangeHex, getMapConfiguration())%2 == 0)) {
            return null;
        }

        for(int x = 0; x < 6; x++){
            Hex temp = getAdjacentHex(rangeHex, x);
            if(temp != null && temp.getExtendedHexBorder().contains(status.currentCol, status.currentRow)) {

                // ignore any pairs that include source/target hex
                if(!temp.equals(status.sourceHex) && !temp.equals(status.targetHex)){
                    return new AdjacentHexes(rangeHex, temp);
                }
            }
        }
        for(int x = 0; x < 6; x++){

            if(rangeHex.getLocationHexside(rangeHex.getNearestLocation(status.currentCol, status.currentRow))==x) {
                Hex temp = getAdjacentHex(rangeHex, x);
                // ignore any pairs that include source/target hex
                if(temp != null && !temp.equals(status.sourceHex) && !temp.equals(status.targetHex)){
                    return new AdjacentHexes(rangeHex, temp);
                }
            }
        }

        return null;
    }

    /**
     * A class that allows the LOS status to be passed to various methods and classes
     * The constructor initializes the LOS status
     * Note that all properties are public to eliminate getter/setter clutter
     */
    private class LOSStatus {

        public Location source;
        public boolean useAuxSourceLOSPoint;
        public Location target;
        public boolean useAuxTargetLOSPoint;
        public LOSResult result;
        public VASL.LOS.VASLGameInterface vaslGameInterface;
        public IllumGunFlash illumGunFlash;

        // location variables
        public int sourceX;
        public int sourceY;
        public int targetX;
        public int targetY;

        // direction variables
        public int colDir;
        public int rowDir;
        public int numCols;
        public double deltaY;

        // hindrance, etc. variables
        public boolean blocked = false;
        public String reason = "";

        public Terrain currentTerrain = null;
        public boolean currentTerrainfromCounter=false;
        public int currentTerrainHgt = 0;
        public int groundLevel = -9999;

        // hex data variables
        public Hex sourceHex;
        public Hex targetHex;
        public Hex currentHex;
        public Hex tempHex = null;
        public int sourceElevation;
        public int targetElevation;
        public int range;
        public int rangeToSource = 0;
        public int rangeToTarget;

        // bridge stuff
        public Shape bridgeArea = null;
        public Shape bridgeRoadArea = null;
        public Bridge bridge = null;

        public boolean continuousSlope = true;
        public boolean LOSLeavesBuilding;
        public boolean LOSis60Degree;
        public boolean LOSisHorizontal;

        private final static int NONE = -1;
        private int[] sourceExitHexsides = {NONE, NONE};
        private int[] targetEnterHexsides = {NONE, NONE};


        // need lots of variables to track state of LOS across hillocks
        public boolean startsOnHillock;
        public boolean endsOnHillock;
        public Hillock crossingHillock = null; // LOS is currently crossing this hillock
        public HashSet<Hillock> crossedHillocks = new HashSet<Hillock>();  // hillocks that have been crossed (starting hillock inclusive)
        public Hillock sourceAdjacentHillock = null;
        public Hillock targetAdjacentHillock = null;
        public Location firstWallCrossed = null;    // the first wall/hedge point/pixel touched by LOS
        public Point firstWallPoint = null;
        public Hex firstRubbleCrossed = null;       // ditto for rubble
        public Hex firstHalfLevelHindrance = null;  // ditto for the first half-level hindrance

        // LOS across slope hexside
        boolean slopes;

        // Exiting depression restriction placed when looking out of a depression
        // to a higher elevation where the "elevation difference <= range" restriction has not
        // been satisfied. Must be satisfied before leaving the depression.
        public boolean exitsSourceDepression;

        public Hex ignoreGroundLevelHex = null;

        // Entering depression restriction placed when looking into a depression
        // reverse of above
        public boolean entersTargetDepression;
        // added by DR to enable LOS along a depression
        public boolean depressionhexsidesreducerange = false;
        public Hex previousHex;

        // grid column entry/exit points
        public double enter;
        public double exit;
        public int currentCol;
        public int currentRow;

        public double slope;

        private LOSStatus(Location source, boolean useAuxSourceLOSPoint, Location target, boolean useAuxTargetLOSPoint, LOSResult result, VASLGameInterface vaslgameinterface, IllumGunFlash illumgunflash) {

            this.source = source;
            this.useAuxSourceLOSPoint = useAuxSourceLOSPoint;
            this.target = target;
            this.useAuxTargetLOSPoint = useAuxTargetLOSPoint;
            this.result = result;
            this.vaslGameInterface = vaslgameinterface;
            this.illumGunFlash = illumgunflash;

            // start and end points
            sourceX = useAuxSourceLOSPoint ? (int) source.getAuxLOSPoint().getX() : (int) source.getLOSPoint().getX();
            sourceY = useAuxSourceLOSPoint ? (int) source.getAuxLOSPoint().getY() : (int) source.getLOSPoint().getY();
            targetX = useAuxTargetLOSPoint ? (int) target.getAuxLOSPoint().getX() : (int) target.getLOSPoint().getX();
            targetY = useAuxTargetLOSPoint ? (int) target.getAuxLOSPoint().getY() : (int) target.getLOSPoint().getY();

            // direction variables
            colDir = targetX - sourceX < 0 ? -1 : 1;
            rowDir = targetY - sourceY < 0 ? -1 : 1;
            numCols = Math.abs(targetX - sourceX) + 1;

            // hex data variables
            sourceHex = source.getHex();
            targetHex = target.getHex();
            currentHex = sourceHex;

            setSourceAndTargetElevations();


            range = range(sourceHex, targetHex, source.getHex().getMap().getMapConfiguration());

            rangeToTarget = range;

            LOSLeavesBuilding = !sourceHex.getCenterLocation().getTerrain().isBuilding();

            // "rise" per grid column
            deltaY = ((double) targetY - (double) sourceY) / (double) numCols;

            // grid column entry/exit points
            enter = (double)sourceY;
            exit = enter + deltaY;

            // initialize some result variables
            result.setRange(rangeToTarget);

            // LOS slope variables
            LOSisHorizontal = (sourceY == targetY);
            result.setLOSisHorizontal(LOSisHorizontal);
            slope = Math.abs((double) (sourceY - targetY) / (double) (sourceX - targetX));


            // set the tolerance to compensate for "fuzzy" geometry of VASL boards
            // DR added >5 test as need larger tolerance at short range on RB board
            //TODO - this is a kludge and fails at very long ranges - replace with algorithm
            double tolerance = 0.05;
            if (range >= 5 && range <= 15) {

                tolerance = 0.03;
            }
            else if (range > 15) {

                tolerance = 0.015;
            }
            LOSis60Degree = Math.abs(slope - StrictMath.tan(Math.toRadians(60.0))) < tolerance;
            result.setLOSis60Degree(LOSis60Degree);

            // set the result with the slope information
            if (LOSis60Degree) {
                if (colDir == 1) {
                    if (rowDir == 1) {
                        result.setSourceExitHexspine(3);
                        result.setTargetEnterHexspine(0);
                    }
                    else {
                        result.setSourceExitHexspine(1);
                        result.setTargetEnterHexspine(4);
                    }
                }
                else {
                    if (rowDir == 1) {
                        result.setSourceExitHexspine(4);
                        result.setTargetEnterHexspine(1);
                    }
                    else {
                        result.setSourceExitHexspine(0);
                        result.setTargetEnterHexspine(3);
                    }
                }
            }
            else if (slope == 0.0) {
                if (colDir == 1) {
                    result.setSourceExitHexspine(2);
                    result.setTargetEnterHexspine(5);
                }
                else {
                    result.setSourceExitHexspine(5);
                    result.setTargetEnterHexspine(2);
                }
            }
            setEnterExitHexsides();

            // DR  revised the depression restiction code below and moved it from above to make use of LOSisHorizontal, etc
            // Exiting depression restriction placed when looking out of a depression
            // to a higher elevation where the "elevation difference <= range" restriction has not
            // been satisfied. Must be satisfied before leaving the depression.

            double sourceadj=0;
            double targetadj=0;

            if(source.getTerrain().isRooftop() && source.getLevelInHex() !=1) {
                sourceadj=-1;
            }
            if(target.getTerrain().isRooftop() && target.getLevelInHex() !=1) {
                targetadj=-1;
            }
            exitsSourceDepression =
                    source.isDepressionTerrain() &&
                            (
                                (
                                    (targetElevation+ targetadj) - (sourceElevation+sourceadj) > 0 &&       //source is below target; elev diff is <= range; need to check when
                                    (targetElevation+ targetadj) - (sourceElevation+sourceadj) <= range && range!=1
                                ) ||   //evel diff = range due to depression cliffs (except when adjacent)
                                    (
                                        (LOSis60Degree || LOSisHorizontal) && exitsDepressionTerrainHexside()
                                    ) ||       //LOS along hexside; one exit hexside is a depression
                                    (targetElevation+targetadj == sourceElevation+sourceadj) ||                       //source is same elevation as target
                                    (sourceElevation+ sourceadj > targetElevation+targetadj)
                            );                        //source is above target

            // Entering depression restriction placed when looking into a depression; reverse of above
            entersTargetDepression =
                    target.isDepressionTerrain() &&
                            (((sourceElevation+ sourceadj) - (targetElevation+targetadj) > 0 &&       //target is below source; elev diff is <= range; need to check when
                                    (sourceElevation+sourceadj) - (targetElevation+targetadj) <= range && range!=1) ||    //evel diff = range due to depression cliffs (except when adjacent)
                                    ((LOSis60Degree || LOSisHorizontal) && entersDepressionTerrainHexside()) ||       //LOS along hexside; one entry hexside is a depression
                                    (targetElevation+targetadj == sourceElevation+sourceadj) ||                       //target is same elevation as source
                                    (targetElevation+targetadj > sourceElevation+sourceadj));                         //target is above source

            // slope rules are in effect if the higher location is up-slope
            slopes = (exitsSlopeHexside() && sourceElevation >= targetElevation) ||
                    (entersSlopeHexside() && targetElevation >= sourceElevation);

            // initialize hillock status
            startsOnHillock = HILLOCK.equals(source.getTerrain().getName()) || slopes;
            endsOnHillock = HILLOCK.equals(target.getTerrain().getName());
            if(startsOnHillock) {
                crossingHillock = getHillock(sourceHex);
            }
            setAdjacentToHillock();
        }

        /**
         * @return true if the LOS exits the source hex via a slope hexside
         */
        public boolean exitsSlopeHexside() {

            if(sourceExitHexsides[0] != NONE && sourceHex.hasSlope(sourceExitHexsides[0])) {
                return true;
            }
            else if(sourceExitHexsides[1] != NONE && sourceHex.hasSlope(sourceExitHexsides[1])) {
                return true;
            }
            return false;
        }

        /**
         * @return true if the LOS enters the target hex via a slope hexside
         */
        public boolean entersSlopeHexside() {

            if(targetEnterHexsides[0] != NONE && targetHex.hasSlope(targetEnterHexsides[0])) {
                return true;
            }
            else if(targetEnterHexsides[1] != NONE && targetHex.hasSlope(targetEnterHexsides[1])) {
                return true;
            }
            return false;
        }
        /**
         * @return true if the LOS exits the source hex via a depression terrain hexside; added by DR
         */
        public boolean exitsDepressionTerrainHexside() {
            if (LOSis60Degree || LOSisHorizontal) {
                return false;
            }
            if(sourceExitHexsides[0] != NONE && sourceHex.getHexsideLocation(sourceExitHexsides[0]).isDepressionTerrain()) {
                return true;
            }
            else if(sourceExitHexsides[1] != NONE && sourceHex.getHexsideLocation(sourceExitHexsides[1]).isDepressionTerrain()) {
                return true;
            }
            return false;
        }

        /**
         * @return true if the LOS enters the target hex via a depression terrain hexside; added by DR
         */
        public boolean entersDepressionTerrainHexside() {
            if (LOSis60Degree || LOSisHorizontal) {
                return false;
            }
            if(targetEnterHexsides[0] != NONE && targetHex.getHexsideLocation(targetEnterHexsides[0]).isDepressionTerrain()) {
                return true;
            }
            else if(targetEnterHexsides[1] != NONE && targetHex.getHexsideLocation(targetEnterHexsides[1]).isDepressionTerrain()) {
                return true;
            }
            return false;
        }
        /**
         * @return true if the LOS exits the source hex via a crest line hexside; added by DR
         * three test; if any one is true then return true
         * 1. sourceHex and adjacenthex have different base height
         * 2. sourceHex is Depression terrain and hexside is a depression hexside and adjacent hex is not depression (base heights are equal else first test would have been true
         * 3. sourceHex is not depression terrain and adjacent hex is depression terrain and hexside is a depression hexside (base heihts are equal else first test would have been true
         */
        public boolean exitHexsideIsCrest() {
            if((sourceExitHexsides[0] != NONE && sourceHex.getBaseLevelofHex() !=  getAdjacentHex(sourceHex, sourceExitHexsides[0]).getBaseLevelofHex()) ||
                    (sourceExitHexsides[0] != NONE &&
                            (sourceHex.isDepressionTerrain() && sourceHex.getHexsideLocation(sourceExitHexsides[0]).isDepressionTerrain()  && !getAdjacentHex(sourceHex, sourceExitHexsides[0]).isDepressionTerrain()) ||
                            (!sourceHex.isDepressionTerrain() && sourceHex.getHexsideLocation(sourceExitHexsides[0]).isDepressionTerrain() &&  getAdjacentHex(sourceHex, sourceExitHexsides[0]).isDepressionTerrain()) ))   {
                return true;
            }
            else if((sourceExitHexsides[1] != NONE && sourceHex.getBaseLevelofHex() !=  getAdjacentHex(sourceHex, sourceExitHexsides[1]).getBaseLevelofHex()) ||
                    (sourceExitHexsides[1] != NONE &&
                            (sourceHex.isDepressionTerrain() && sourceHex.getHexsideLocation(sourceExitHexsides[1]).isDepressionTerrain()  && !getAdjacentHex(sourceHex, sourceExitHexsides[1]).isDepressionTerrain()) ||
                            (!sourceHex.isDepressionTerrain() && sourceHex.getHexsideLocation(sourceExitHexsides[1]).isDepressionTerrain() &&  getAdjacentHex(sourceHex, sourceExitHexsides[1]).isDepressionTerrain()) )) {
                return true;
            }
            return false;
        }

        /**
         * @return true if the LOS enters the target hex via a crest line hexside; added by DR
         * three test; if any one is true then return true
         * 1. targetHex and adjacenthex have different base height
         * 2. targetHex is Depression terrain and hexside is a depression hexside and adjacent hex is not depression (base heights are equal else first test would have been true
         * 3. targetHex is not depression terrain and adjacent hex is depression terrain and hexside is a depression hexside (base heihts are equal else first test would have been true
         */
        public boolean enterHexsideIsCrest() {
            //error handling
            if (targetHex == null){return false;}
            if((targetEnterHexsides[0] != NONE && targetHex.getBaseLevelofHex() !=  getAdjacentHex(targetHex, targetEnterHexsides[0]).getBaseLevelofHex()) ||
                    (targetEnterHexsides[0] != NONE &&
                            (targetHex.isDepressionTerrain() && targetHex.getHexsideLocation(targetEnterHexsides[0]).isDepressionTerrain()  && !getAdjacentHex(targetHex, targetEnterHexsides[0]).isDepressionTerrain()) ||
                            (!targetHex.isDepressionTerrain() && targetHex.getHexsideLocation(targetEnterHexsides[0]).isDepressionTerrain() &&  getAdjacentHex(targetHex, targetEnterHexsides[0]).isDepressionTerrain()) ))  {
                return true;
            }
            else if((targetEnterHexsides[1] != NONE && targetHex.getBaseLevelofHex() !=  getAdjacentHex(targetHex, targetEnterHexsides[1]).getBaseLevelofHex()) ||
                    (targetEnterHexsides[1] != NONE &&
                            (targetHex.isDepressionTerrain() && targetHex.getHexsideLocation(targetEnterHexsides[1]).isDepressionTerrain()  && !getAdjacentHex(targetHex, targetEnterHexsides[1]).isDepressionTerrain()) ||
                            (!targetHex.isDepressionTerrain() && targetHex.getHexsideLocation(targetEnterHexsides[1]).isDepressionTerrain() &&  getAdjacentHex(targetHex, targetEnterHexsides[1]).isDepressionTerrain()) )) {
                return true;
            }
            return false;
        }

        /**
         * Determines the total elevation of the source and target locations used in a LOS Check
         * The base formula is Base Level of Hex (-2 to + 7 or 8) + Level of Location within the hex (as measured as the difference from the Base Level of Hex)
         * EG 2nd level of a building on a Level 1 Hill: total elevation = 1 (Base Level of Hex) + 2(Level of Location within Hex) = 3
         *
         * Special Cases where this formula does not work are handled
         *
         * ToDo fix inconsistencies in LOS code as of Jan 2025
         * There are known situations where the LOS code is not generating the required data correctly
         * In particluar, a number of special locations are being created using their total elevation instead of their level within the hex:
         * Bridges
         * Need to check Entrenchments
         * crest
         * Virtual Levels
         * building levels
         */
        private void setSourceAndTargetElevations() {

            // code to fix vertex los
            int leveladj = 0;
            if (!source.isCenterLocation() && sourceHex.isDepressionTerrain()){
                leveladj =1;
            }
            sourceElevation = sourceHex.getBaseLevelofHex() + source.getLevelInHex() + leveladj;

            leveladj = 0;
            if (!target.isCenterLocation() && targetHex.isDepressionTerrain()){
                leveladj=1;
            }
            targetElevation = targetHex.getBaseLevelofHex() + target.getLevelInHex() + leveladj;
        }
        /**
         * Adjusts the hillock status variables for a new hex
         */
        private void setHillockStatus() {

            final Hillock hillock = getHillock(currentHex);

            // add hillocks crossed as appropriate
            if(crossingHillock != null && hillock == null){

                crossedHillocks.add(crossingHillock);
                crossingHillock = null;
            }
            else if(crossingHillock == null && hillock != null) {

                crossingHillock = hillock;
            }

            // because rubble is inherent terrain we can put this check here
            if(STONE_RUBBLE.equals(currentTerrain.getName())) {
                if (STONE_RUBBLE.equals(currentHex.getCenterLocation().getTerrain().getName()) ||
                        STONE_RUBBLE.equals(vaslGameInterface.getTerrain(currentHex))) {
                    if (firstRubbleCrossed == null) {
                        firstRubbleCrossed = currentHex;
                    }
                }
            }
            else if (WOODEN_RUBBLE.equals(currentTerrain.getName())) {
                if (WOODEN_RUBBLE.equals(currentHex.getCenterLocation().getTerrain().getName()) ||
                        WOODEN_RUBBLE.equals(vaslGameInterface.getTerrain(currentHex))) {
                    if (firstRubbleCrossed == null) {
                        firstRubbleCrossed = currentHex;
                    }
                }
            }
        }

        /**
         * Set the adjacent hillocks variables
         */
        private void setAdjacentToHillock() {

            if(!startsOnHillock) {
                if(sourceExitHexsides[0] != NONE &&
                        getAdjacentHex(sourceHex, sourceExitHexsides[0]) != null &&
                        HILLOCK.equals(getAdjacentHex(sourceHex, sourceExitHexsides[0]).getCenterLocation().getTerrain().getName())) {
                    sourceAdjacentHillock = getHillock(getAdjacentHex(sourceHex, sourceExitHexsides[0]));
                }
                if(sourceExitHexsides[1] != NONE &&
                        getAdjacentHex(sourceHex, sourceExitHexsides[1]) != null &&
                        HILLOCK.equals(getAdjacentHex(sourceHex, sourceExitHexsides[1]).getCenterLocation().getTerrain().getName())) {
                    sourceAdjacentHillock = getHillock(getAdjacentHex(sourceHex, sourceExitHexsides[1]));

                }
            }

            if(!endsOnHillock) {
                if(targetEnterHexsides[0] != NONE &&
                        getAdjacentHex(targetHex, targetEnterHexsides[0]) != null &&
                        HILLOCK.equals(getAdjacentHex(targetHex, targetEnterHexsides[0]).getCenterLocation().getTerrain().getName())) {
                    targetAdjacentHillock = getHillock(getAdjacentHex(targetHex, targetEnterHexsides[0]));

                }
                if(targetEnterHexsides[1] != NONE &&
                        getAdjacentHex(targetHex, targetEnterHexsides[1]) != null &&
                        HILLOCK.equals(getAdjacentHex(targetHex, targetEnterHexsides[1]).getCenterLocation().getTerrain().getName())) {
                    targetAdjacentHillock = getHillock(getAdjacentHex(targetHex, targetEnterHexsides[1]));

                }
            }
        }

        /**
         * Sets which hexsides the LOS enters/exits the source/target hexes
         * Will be two values if exiting via hexspine, otherwise one
         */
        private void setEnterExitHexsides() {


            boolean sourceSet = false;
            boolean targetSet = false;
            if(source.isCenterLocation()) {

                sourceExitHexsides = getExitFromCenterHexsides();
                sourceSet = true;
            }

            if(target.isCenterLocation()) {

                // will be the opposite of the enter logic
                targetEnterHexsides = getExitFromCenterHexsides();
                targetEnterHexsides[0] = Hex.getOppositeHexside(targetEnterHexsides[0]);
                targetEnterHexsides[1] = Hex.getOppositeHexside(targetEnterHexsides[1]);
                targetSet = true;

            }
            if(!sourceSet) {

                // if more than two hexsides are touched and the LOS start/ends on a vertex then the vertex hexsides can be thrown out
                HashSet<Integer> hexsides = getHexsideCrossed(sourceHex);
                if(hexsides.size() > 2) {
                    removeVertexHexsides(sourceHex, hexsides);
                }

                Iterator<Integer> i = hexsides.iterator();
                if(i.hasNext()) {
                    sourceExitHexsides[0] = i.next();
                    if(i.hasNext()) {
                        sourceExitHexsides[1] = i.next();
                    }
                }
            }
            if(!targetSet){

                // if more than two hexsides are touched and the LOS start/ends on a vertex then the vertex hexsides can be thrown out
                HashSet<Integer> hexsides = getHexsideCrossed(targetHex);
                if(hexsides.size() > 2) {
                    removeVertexHexsides(targetHex, hexsides);
                }

                Iterator<Integer> i = hexsides.iterator();
                if(i.hasNext()) {
                    targetEnterHexsides[0] = i.next();
                    if(i.hasNext()) {
                        targetEnterHexsides[1] = i.next();
                    }
                }
            }
        }

        /**
         * @return the set of hexsides in the source hex touched by the LOS if source is the center location
         */
        public int[] getExitFromCenterHexsides() {

            final double slope = (double) (sourceY - targetY) / (double) (sourceX - targetX);

            int[] exitHexsides = {NONE, NONE};

            if(slope == Double.POSITIVE_INFINITY) {
                exitHexsides[0] = 0;
            }
            else if(slope == Double.NEGATIVE_INFINITY) {
                exitHexsides[0] = 3;
            }
            else if(LOSisHorizontal) {
                if(colDir == 1) {
                    exitHexsides[0] = 1;
                    exitHexsides[1] = 2;
                }
                else {
                    exitHexsides[0] = 4;
                    exitHexsides[1] = 5;
                }
            }
            else if (LOSis60Degree) {
                if(colDir == 1) {
                    if (slope > 0) {
                        exitHexsides[0] = 2;
                        exitHexsides[1] = 3;
                    }
                    else {
                        exitHexsides[0] = 0;
                        exitHexsides[1] = 1;
                    }
                }
                else  {
                    if (slope > 0) {
                        exitHexsides[0] = 5;
                        exitHexsides[1] = 0;
                    }
                    else {
                        exitHexsides[0] = 3;
                        exitHexsides[1] = 4;
                    }
                }
            }
            else {

                HashSet<Integer> hexsides = getHexsideCrossed(sourceHex);
                Iterator<Integer> i = hexsides.iterator();
                if(i.hasNext()) {
                    exitHexsides[0] = i.next();
                }
            }

            return exitHexsides;
        }

        /**
         * @param hex the hex
         * @return returns the set of hexsides touched by the LOS
         */
        private HashSet<Integer> getHexsideCrossed(Hex hex) {

            // convert hexsides to lines and check for intersection
            Line2D.Double losLine = new Line2D.Double(sourceX, sourceY, targetX, targetY);

            // This algorithm courtesy of http://stackoverflow.com/questions/5184815/java-intersection-point-of-a-polygon-and-line

            try {
                final PathIterator polyIt = hex.getExtendedHexBorder().getPathIterator(null); //Getting an iterator along the polygon path
                final double[] coords = new double[6];      // Double array with length 6 needed by iterator
                final double[] firstCoords = new double[2]; // First point (needed for closing polygon path)
                final double[] lastCoords = new double[2];  // Previously visited point
                polyIt.currentSegment(firstCoords);         // Getting the first coordinate pair
                lastCoords[0] = firstCoords[0];             // Priming the previous coordinate pair
                lastCoords[1] = firstCoords[1];
                polyIt.next();

                HashSet<Integer> hexsides = new HashSet<Integer>();
                int hexside = 0;
                while(!polyIt.isDone()) {
                    final int type = polyIt.currentSegment(coords);
                    switch(type) {
                        case PathIterator.SEG_LINETO : {
                            final Line2D.Double currentLine = new Line2D.Double(lastCoords[0], lastCoords[1], coords[0], coords[1]);
                            if(currentLine.intersectsLine(losLine)) {
                                hexsides.add(hexside);
                            }
                            lastCoords[0] = coords[0];
                            lastCoords[1] = coords[1];
                            break;
                        }
                        case PathIterator.SEG_CLOSE : {
                            final Line2D.Double currentLine = new Line2D.Double(coords[0], coords[1], firstCoords[0], firstCoords[1]);
                            if(currentLine.intersectsLine(losLine)) {
                                hexsides.add(hexside);
                            }
                            break;
                        }
                        default : {
                            return null;
                        }
                    }
                    polyIt.next();
                    hexside++;
                }
                return hexsides;
            }
            catch (Exception e){

                return null;
            }
        }

        /**
         * Removes hexsides whose vertex starts/ends on the LOS end point
         * @param hexsides
         */
        private void removeVertexHexsides(Hex hex, HashSet<Integer> hexsides) {

            Iterator iterator = hexsides.iterator();
            while(iterator.hasNext()){
                Integer i = (Integer) iterator.next();
                if((hex.getHexsideLocation(i).getLOSPoint().x    == sourceX && hex.getHexsideLocation(i).getLOSPoint().y == sourceY) ||
                        (hex.getHexsideLocation(i).getAuxLOSPoint().x == sourceX && hex.getHexsideLocation(i).getAuxLOSPoint().y == sourceY) ||
                        (hex.getHexsideLocation(i).getLOSPoint().x    == targetX && hex.getHexsideLocation(i).getLOSPoint().y == targetY) ||
                        (hex.getHexsideLocation(i).getAuxLOSPoint().x == targetX && hex.getHexsideLocation(i).getAuxLOSPoint().y == targetY)
                        ) {
                    iterator.remove();
                }
            }
        }
    }

    /**
     * Applies the LOS rules to a single point; adjusts the status if the LOS enters a new hex
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean applyLOSRules(LOSStatus status, LOSResult result) {

        // if there's a terrain counter in the hex use that terrain instead unless entrenchment
        // need to do source/target separately from intervening hexes
        // check vaslGameInterface is initialized
        if(status.vaslGameInterface != null )  {
           // check tempHex is not source/target and contains a terrain counter
           if(status.tempHex != status.sourceHex && status.tempHex != status.targetHex && status.vaslGameInterface.getTerrain(status.tempHex)!= null) {
              // check for entrenchment counters
             if (!getTerrain(status.vaslGameInterface.getTerrain(status.tempHex)).isEntrenchmentTerrain()) {
                applyInterveningCounterValues(status);
             }
           }
           else if (status.vaslGameInterface.getTerrain(status.tempHex)!= null) {
             // check for Rowhouse/Factory bar/breach counters
             if (!getTerrain(status.vaslGameInterface.getTerrain(status.tempHex)).isRowhouseFactoryWallOrBreach() &&
                     !getTerrain(status.vaslGameInterface.getTerrain(status.tempHex)).isSteeple()) {
                   applySourceTargetCounterValues(status);
             }
           }
        }

        try {
            status.currentTerrainHgt = status.currentTerrain.getHeight();
        }
        catch (Exception e) {
            return true;
        }
        HashSet<Integer> hexsides;
        // code added by  DR to enable RB rr embankments and Partial Orchards
        hexsides = status.getHexsideCrossed(status.tempHex);

        boolean RBrrembankmentsexist = false; // set flag to avoid unnecessary calls to CheckRBrrembankments()
        //boolean PartialOrchardssexist = false; // set flag to avoid unnecessary calls to CheckPartialOrchards()
        // code added by DR to enable roofless factory hexes
        Terrain previousTerrain = null;
        // are we in a new hex?
        boolean insamehex = false;
        if (!status.tempHex.equals(status.currentHex)) {
            //store terrain in previous hex (needed when checking depression hexsides; added by DR)
            boolean newequalsprevioushex=false;
            RBrrembankmentsexist=false; // set every time new hex entered
            //PartialOrchardssexist=false;
            previousTerrain = status.currentHex.getCenterLocation().getTerrain();
            if(status.previousHex ==null) {
                // no previous hex set in this LOS test
                status.previousHex = status.currentHex;
            }
            else if(!status.previousHex.equals(status.tempHex) && status.currentHex != null){
                // previous hex exists and is not the same as the new hex
                status.previousHex = status.currentHex;
            }
            else {
                // previous hex value equals new hex; sometimes happens around vertices or along hexsides
                newequalsprevioushex = true;
            }
            status.currentHex = status.tempHex;

            status.rangeToSource = range(status.currentHex, status.sourceHex, getMapConfiguration());
            status.rangeToTarget = range(status.currentHex, status.targetHex, getMapConfiguration());

            // set the bridge variables
            status.bridge = status.currentHex.getBridge();

            if (status.bridge != null) {

                // set bridge area
                status.bridgeArea = status.bridge.getShape();
                status.bridgeRoadArea = status.bridge.getRoadShape();
            }

            // still continuous slope?
            if (Math.abs(status.sourceElevation - status.currentHex.getBaseLevelofHex()) != status.rangeToSource) {

                status.continuousSlope = false;
            }
            int rangeadj = 0;
            double sourceadj=0;
            double targetadj=0;

            if(status.source.getTerrain().isRooftop() && status.source.getLevelInHex() !=1) {
                sourceadj=-0.5;
            }
            if(status.target.getTerrain().isRooftop() && status.target.getLevelInHex() !=1) {
                targetadj = -0.5;
            }
            if(losFollowsDepression(status, sourceadj, targetadj, newequalsprevioushex)) {
                status.ignoreGroundLevelHex = status.currentHex;
            }

            // set the hillocks status
            status.setHillockStatus();

            // do RrEmbankment/Partial Orchard terrain check here
            Terrain checkhexside;
            for (Integer hexside : hexsides) {
                // get Terrain for hexside
                checkhexside = status.currentHex.getHexsideTerrain(hexside);
                if (checkhexside != null) {
                    // if Terrain is RB rrembankment or Partial Orchard then set flag
                    if (checkhexside.isHexsideTerrain() && checkhexside.getName().contains("Rrembankment")) {
                        RBrrembankmentsexist = true;
                        break;
                    //}else if (checkhexside.isHexsideTerrain() && checkhexside.getName().contains(PARTIALORCHARD)){
                    //    PartialOrchardssexist = true;
                    //    break;
                    }
                }


            }
        } else {
            insamehex = true;
        }

        // check for hexside counter terrain (ie walls, hedges, drifts, roadblocks, etc) and reset value of currentTerrain if found
        int usehexside = -1;
        for (Integer hexside : hexsides) {
            CounterMetadata counter = null;
            if (status.vaslGameInterface.getHexside(status.currentHex) != null) {
                counter = status.vaslGameInterface.getHexside((status.currentHex));
                usehexside = counter.getHexside();
            }
            else if (status.vaslGameInterface.getHexside(status.previousHex) != null) {
                counter = status.vaslGameInterface.getHexside((status.previousHex));
                usehexside = status.previousHex.getOppositeHexside(counter.getHexside());
            }
            else {
                for ( int hside = 0 ; hside < 6 ; hside++) {
                    if (status.currentHex.isPointOnHexside(status.currentCol, status.currentRow, hside, 2, 3)) {
                        Hex testhex = getAdjacentHex(status.currentHex, hside);
                        if (status.vaslGameInterface.getHexside(testhex) != null) {
                            counter = status.vaslGameInterface.getHexside((testhex));
                            if (counter.getHexside() == testhex.getOppositeHexside(hside)) {
                                usehexside = hside;
                            }
                            else {
                                counter = null;
                            }
                            break;
                        }
                    }
                }
            }
            if (counter != null){
                if (counter.getName().contains("Overlay")) {
                    if (usehexside == -1 ){  //Hedge, Wall, Bocage
                        status.currentTerrain = getTerrainFromOverlayCounterImage(status, getOverlayPiece(status), usehexside);
                    }
                    else if (status.currentHex.isPointOnHexside(status.currentCol, status.currentRow, usehexside,2,3)) { //counter.getHexside())) {
                        // draggable overlay of hexside: Hedge, Wall, Bocage, Rowhouse/Factory Bar and Breach - others?
                        status.currentTerrain = getTerrainFromOverlayCounterImage(status, getOverlayPiece(status), hexside);
                    }
                } else if (hexside == counter.getCoverArch()) {
                    // counter metadata includes which hexside is terrain
                    status.currentTerrain = getTerrain(counter.getTerrain());
                } else {
                    // los is along hexside which has terrain
                    if (status.LOSis60Degree || status.LOSisHorizontal) {
                        if (status.sourceExitHexsides[0] == counter.getCoverArch() ||
                                status.sourceExitHexsides[1] == counter.getCoverArch() ||
                                status.targetEnterHexsides[0] == counter.getCoverArch() ||
                                status.targetEnterHexsides[1] == counter.getCoverArch() ||
                                status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentRow, status.currentCol)) == counter.getCoverArch()) {
                            status.currentTerrain = getTerrain(counter.getTerrain());
                        }
                    }
                }
                status.currentTerrainHgt = status.currentTerrain.getHeight();
                break;
            }
        }
        // check the LOS rules
        if (checkNVRRule(status, result)){
            return true;
        }

        if (checkDepressionRule(status, result)) {
            return true;
        }
        if (checkBuildingRestrictionRule(status, result, previousTerrain)) {
            return true;
        }
        if (status.currentTerrain.isHexsideTerrain() && !status.currentTerrain.isCliff()) {
            if (checkHexsideTerrainRule(status, result)) {
                return true;
            }
        }

        //else if (RBrrembankmentsexist) {  // || PartialOrchardssexist) {
            if (checkRBrrembankments(status, result, hexsides)) {
               return true;
            }

        //}
        if (checkPartialOrchards(status, result, hexsides)) {
            return true;
        }
        if(checkHexSmokeRule(status, result)) {
            return true;
        }
        if(checkVehicleHindranceRule(status, result, insamehex)) {
            return true;
        }
        if(checkOBAHindranceRule(status, result)) {
            return true;
        }

        // We can ignore the current hex if we're in source/target and LOS is from center location
        // (non-center location implies bypass and LOS may be blocked)
        // Redoing this code April 25 as it is indecipherable and not working properly
       /* if (((!status.currentHex.equals(status.sourceHex) && (status.range != status.rangeToTarget || (status.range == status.rangeToTarget && !status.source.isCenterLocation())))
                && (!status.currentHex.equals(status.targetHex) && (status.range != status.rangeToSource || (status.range == status.rangeToSource && !status.target.isCenterLocation()))) ||
                (status.currentHex.equals(status.sourceHex) && !status.currentTerrain.isOpen() && !status.currentTerrain.isHexsideTerrain() && !status.source.isCenterLocation()) ||
                (status.currentHex.equals(status.targetHex) && !status.currentTerrain.isOpen() && !status.currentTerrain.isHexsideTerrain() && !status.target.isCenterLocation()) ||
                //added this Jan 2017 to correct error in bypass check when LOS is along the hexside in the targethex
                ((status.range == status.rangeToSource && (status.LOSis60Degree || status.LOSisHorizontal)) && !status.currentTerrain.isOpen() && !status.currentTerrain.isHexsideTerrain() && !status.target.isCenterLocation())))
*/
        boolean test1 = false; boolean test2 = false; boolean test3 = false; boolean test4 = false; boolean test5 = false;
        if (((!status.currentHex.equals(status.sourceHex) && (status.range != status.rangeToTarget || (status.range == status.rangeToTarget && !status.source.isCenterLocation()))))) {
            test1 = true;
        }
        if (test1){
            if (!status.currentHex.equals(status.targetHex) && (status.range != status.rangeToSource || (status.range == status.rangeToSource && !status.target.isCenterLocation()))) {
                test2 = true;
            }
            else if (status.currentHex.equals(status.sourceHex) && !status.currentTerrain.isOpen() && !status.currentTerrain.isHexsideTerrain() && !status.source.isCenterLocation()) {
                test3 = true;
            }
            else if (status.currentHex.equals(status.targetHex) && !status.currentTerrain.isOpen() && !status.currentTerrain.isHexsideTerrain() && !status.target.isCenterLocation()) {
                test4 = true;
            }
            else if ((status.range == status.rangeToSource && (status.LOSis60Degree || status.LOSisHorizontal)) && !status.currentTerrain.isOpen() &&
                    !status.currentTerrain.isHexsideTerrain() && !status.target.isCenterLocation()) {
                //added this Jan 2017 to correct error in bypass check when LOS is along the hexside in the targethex
                test5 = true;
            }
        }
        if(test1 && (test2 || test3 || test4 || test5))    {
            // ignore inherent terrain that "spills" into adjacent hex
            if(status.currentTerrain.isInherentTerrain() && !status.currentHex.getCenterLocation().getTerrain().equals(status.currentTerrain)) {
                // ignore this check when terrain counter is present
                if(status.vaslGameInterface == null  || (status.vaslGameInterface != null && status.vaslGameInterface.getTerrain(status.currentHex) == null)){
                    // need to hack to handle inherent terrain half hexes abutting another map where the other half-hex determines centerLocation terrain (board down or to the right
                    if (inherentspilltest(status)){
                        return false;
                    }
                }
            }

            // Check LOS rules and return if blocked
            if (checkBridgeHindranceRule(status, result)) {
                return true;
            }
            if (checkGroundLevelRule(status, result)) {
                return true;
            }
            if (checkSplitTerrainRule(status, result)) {
                return true;
            }
            if (checkHalfLevelTerrainRule(status, result)) {
                return true;
            }
            if (checkTerrainIsHigherRule(status, result)) {
                return true;
            }
            if (checkTerrainHeightRule(status, result)) {
                return true;
            }
            if (checkBlindHexRule(status, result)) {
                return true;
            }
            if(checkHillockRule(status, result)) {
                return true;
            }
        }

        // set results if blocked
        if (status.blocked) {
            result.setBlocked(status.currentCol, status.currentRow, status.reason);
            return true;
        }
        return false;
    }
    // this handles terrain overlay counters from the draggable overlays window; mostly one hex in size
    // it does NOT handle overlays added via boardPicker
    protected Terrain getTerrainFromOverlayCounterImage(LOSStatus status, GamePiece overlaypiece, int hexside){
        Terrain imageterrain = null;
        Point imagepoint = new Point();
        BufferedImage img = getImage(overlaypiece);
        // error handling #2550
        if (img == null){
            return getTerrain("Open Ground");
        }
        Location hexsideloc = status.currentHex.getHexsideLocation(hexside);
        imagepoint.x = img.getWidth() / 2 + status.currentCol - (int) (status.currentHex.getHexCenter().getX());
        imagepoint.y = img.getHeight() / 2 + status.currentRow - (int) (status.currentHex.getHexCenter().getY());
        // NPE error handling #2319 - check imagepoint is within bounds of overlay image
        if (img.getWidth() > imagepoint.x && img.getHeight() > imagepoint.y && imagepoint.x >= 0 && imagepoint.y >= 0 ) {  // point must be in bounds of img
            int c = img.getRGB(imagepoint.x, imagepoint.y);
            if ((c >> 24) != 0x00) { // not a transparent pixel
                //Retrieving the R G B values
                Color color = getRGBColor(c);
                // handle some particular special cases here; may resolve differently in future
                if (color.equals(Color.BLACK) && overlaypiece.getName().contains("Rowhouse Bar")) {
                    imageterrain = getTerrain("Rowhouse Wall");
                }
                else if (color.equals(Color.BLACK) && overlaypiece.getName().contains("StoneBreach")) {
                    imageterrain = getTerrain("Breach");
                }
                else if (color.equals(Color.BLACK) ) {
                    imageterrain = getTerrain("Open Ground");
                }
                else {
                    imageterrain = getOverlayTerrainfromColor(color, status);
                    //error handling #2550 NPE when imageterrain == null
                    if (imageterrain != null) {
                        if (imageterrain.isBuilding() &&
                                (overlaypiece.getName().contains("StoneBreach")) || overlaypiece.getName().contains("Wood Breach")) {
                            imageterrain = getTerrain("Breach");
                        }
                    }else {
                        imageterrain = getTerrain("Open Ground");
                    }

                }
            } else {
                // if overlay pixel is transparent use underlying map terrain
                imageterrain = getGridTerrain(status.currentCol, status.currentRow);
            }
        }
        // handle NPE situation by using default terrain
        if (imageterrain == null) {
            imageterrain = getGridTerrain(status.currentCol, status.currentRow);
            if (imageterrain == null) {
                imageterrain = getTerrain("Open Ground");
            }
        }
        return imageterrain;
    }
    // copied from ASLMap - refactor
    private Color getRGBColor(int c){
        final int red = (c & 0x00ff0000) >> 16;
        final int green = (c & 0x0000ff00) >> 8;
        final int blue = c & 0x000000ff;
        return new Color(red, green, blue);
    }
    // copied from ASLMap - refactor
    private Terrain getOverlayTerrainfromColor(Color color, LOSStatus status){
        int terrint = 0;
        for (Board b: status.vaslGameInterface.gameMap.getBoards()) {
            VASLBoard useboard = (VASLBoard) b;
            if (useboard.getVASLBoardArchive() != null) {
                terrint = useboard.getVASLBoardArchive().getTerrainForColor(color);
                break;
            }
        }
        if (terrint >= 0) {
            return getTerrain(terrint);
        }
        return null;
    }

    public static BufferedImage getImage(GamePiece p)
    {
        if (p == null) return null;

        final GamePieceOpImpl op = new GamePieceOpImpl(p);
        return op.eval();
    }
    private void applyInterveningCounterValues(LOSStatus status){
        Terrain counterTerrain = getTerrain(status.vaslGameInterface.getTerrain(status.tempHex));
        if (counterTerrain.isInherentTerrain() || counterTerrain.isOpen()) {
            status.currentTerrain = counterTerrain;
        }
        else {
            if (getOverlayPiece(status) == null) {return;}
            status.currentTerrain = getTerrainFromOverlayCounterImage(status, getOverlayPiece(status), -1);
        }
        status.currentTerrainfromCounter = true;
        if (status.vaslGameInterface.getLevel(status.tempHex) != -99) {
            status.groundLevel = status.vaslGameInterface.getLevel(status.tempHex);
        }
    };

    private void applySourceTargetCounterValues(LOSStatus status){
        if (status.vaslGameInterface.getLevel(status.sourceHex) != -99) {
           status.sourceElevation = status.vaslGameInterface.getLevel(status.sourceHex);

        }
        if (status.vaslGameInterface.getLevel(status.targetHex) != -99 ) {
            status.targetElevation = status.vaslGameInterface.getLevel(status.targetHex);
        }
    }

    private GamePiece getOverlayPiece(LOSStatus status){
        GamePiece[] p = status.vaslGameInterface.gameMap.getPieces();
        for (GamePiece aP : p) {
            Point testpoint = new Point  ((int) aP.getPosition().getX() - status.vaslGameInterface.gameMap.getEdgeBuffer().width, (int) aP.getPosition().getY() - status.vaslGameInterface.gameMap.getEdgeBuffer().height);
            if (status.currentHex.containsExtended(testpoint.x, testpoint.y)) {  // make sure overlay is in current hex
                if (aP instanceof VASSAL.counters.Stack) {
                    for (PieceIterator pi = new PieceIterator(((Stack) aP).getPiecesIterator()); pi.hasMoreElements(); ) {
                        GamePiece piece = pi.nextPiece();
                        if (piece.getProperty("overlay") != null) {  // is overlay
                            return piece;
                            //status.currentTerrain = getTerrainFromOverlayImage(status, piece);
                            //break;
                        }
                    }
                } else {
                    return aP;
                    //status.currentTerrain = getTerrainFromOverlayImage(status, aP);
                    //break;
                }
            }
        }
        return null;
    }

    /**
     * Applies the LOS rules to LOS within the same hex
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkSameHexRule(LOSStatus status, LOSResult result) {
        // in same hex?
        if (status.source.getHex().equals(status.target.getHex())) {

            // Set the range
            result.setRange(0);

            // either unit in the hex center?
            if (status.source.isCenterLocation() ||
                    status.target.isCenterLocation()) {

                // if both locations are building, ensure difference in levels is <= 1 and stairway
                if (status.source.getTerrain().isBuildingTerrain() && status.target.getTerrain().isBuildingTerrain()) {
                    if (Math.abs(status.source.getLevelInHex() - status.target.getLevelInHex()) > 1 ||
                            !status.source.getHex().hasStairway()) {

                        result.setBlocked(
                                (int) status.source.getLOSPoint().getX(),
                                (int) status.source.getLOSPoint().getY(),
                                "Crosses building level or no stairway");
                        return true;
                    }
                }

                // source on a bridge and target under bridge, etc?
                if (((status.source.getTerrain().isBridge() || status.source.getTerrain().isTunnel()) && status.target.isCenterLocation()) ||
                        ((status.target.getTerrain().isBridge() || status.source.getTerrain().isTunnel()) && status.source.isCenterLocation())) {

                    result.setBlocked(
                            (int) status.source.getLOSPoint().getX(),
                            (int) status.source.getLOSPoint().getY(),
                            "Cannot see location under the bridge");
                    return true;
                }

                // otherwise clear
                return true;
            }
        }
        return false;
    }

    /**
     * Checks smoke hindrances for in-hex LOS
     * @param status the LOS status
     * @param result the LOS results
     * @return true if the LOS is blocked
     */
    protected boolean checkSameHexSmokeRule(LOSStatus status, LOSResult result) {

        if (status.source.getHex().equals(status.target.getHex())) {
            if(status.vaslGameInterface != null) {

                HashSet<Smoke> hexSmoke = status.vaslGameInterface.getSmoke(status.source.getHex());
                if (hexSmoke != null && !hexSmoke.isEmpty()) {

                    int hindrance = 0;
                    for (Smoke s: hexSmoke) {

                        if(locationInSmoke(status.source, s)) {
                            hindrance += s.getHindrance() + 1;
                        }
                        if(locationInSmoke(status.target, s)) {
                            hindrance += s.getHindrance();
                        }

                    }

                    if(hindrance > 5) {
                        result.setBlocked(status.sourceX, status.sourceY, "Hindrance total of six or more (B.10)");
                    }
                    else {
                        result.addSmokeHindrance(status.sourceHex, hindrance, status.sourceX, status.sourceY);
                    }
                }
            }
        }
        return result.isBlocked();
    }

    /**
     * @param location a location
     * @param smoke a smoke counter
     * @return true if location is in the smoke
     */
    protected static boolean locationInSmoke(Location location, Smoke smoke) {
        return location.getLevelInHex() >= smoke.getLocation().getLevelInHex() &&
                location.getLevelInHex() < smoke.getLocation().getLevelInHex() + smoke.getHeight();
    }

    /**
     * Applies hindrances to the LOS for any smoke in the given hex
     *
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkHexSmokeRule(LOSStatus status, LOSResult result) {

        // check for smoke in source hex here
        if(status.vaslGameInterface != null) {

            Hex hex = status.currentHex;

            HashSet<Smoke> hexSmoke = status.vaslGameInterface.getSmoke(hex);
            if (hexSmoke != null && !hexSmoke.isEmpty()) {

                int hindrance = 0;
                boolean sourceInSmoke = false;
                for (Smoke s: hexSmoke) {

                    // in source hex?
                    if(hex.equals(status.sourceHex)) {
                        if(locationInSmoke(status.source, s)){
                            hindrance += s.getHindrance() + 1;
                            sourceInSmoke = true;
                        }
                        else {
                            // shooting down through smoke?
                            if(status.source.getAbsoluteHeight() == s.getLocation().getAbsoluteHeight() + s.getHeight() &&
                                    status.target.getAbsoluteHeight() < status.source.getAbsoluteHeight() ){
                                hindrance += s.getHindrance();
                            }
                        }
                    }
                    // in target hex?
                    else if(hex.equals(status.targetHex)) {
                        if(locationInSmoke(status.source, s)){
                            hindrance += s.getHindrance();
                        }
                        // shooting down through smoke?
                        else if(status.target.getAbsoluteHeight() == s.getLocation().getAbsoluteHeight() + s.getHeight() &&
                                status.source.getAbsoluteHeight() < status.target.getAbsoluteHeight() ){
                            hindrance += s.getHindrance();
                        }
                    }
                    else {
                        // source and target level must be within the smoke elevation
                        if (status.source.getAbsoluteHeight() >= s.getLocation().getAbsoluteHeight() &&
                                status.source.getAbsoluteHeight() <= s.getLocation().getAbsoluteHeight() + s.getHeight() &&
                                status.target.getAbsoluteHeight() >= s.getLocation().getAbsoluteHeight() &&
                                status.target.getAbsoluteHeight() <= s.getLocation().getAbsoluteHeight() + s.getHeight()){

                            hindrance += s.getHindrance();
                        }
                        // smoke creates "blind hex"
                        else if (isBlindHex(status, s.getHeight())){

                            hindrance += s.getHindrance();
                        }
                    }
                    // check if blaze is wreck blaze; if so reduce Hindrance to 2
                    if (s.getName().equals("Blaze")) {
                        if (status.vaslGameInterface.getVehicles(hex) != null && !status.vaslGameInterface.getVehicles(hex).isEmpty() ){
                            hindrance = 2;
                        }
                    }
                }


                if(hindrance > 0) {

                    // the max hindrance per location is 3 unless the source location is in the smoke
                    if(sourceInSmoke) {
                        hindrance = hindrance > 4 ? 4 : hindrance;
                    }
                    else {
                        hindrance = hindrance > 3 ? 3 : hindrance;
                    }

                    result.addSmokeHindrance(hex, hindrance, status.currentCol, status.currentRow);
                    if(result.isBlocked()){
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Applies hindrances to the LOS for any vehicle in the given hex
     *
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkVehicleHindranceRule(LOSStatus status, LOSResult result, boolean insamehex) {

        // check for vehicles in source hex here
        if(status.vaslGameInterface != null) {

            Hex hex = status.currentHex;
            HashSet<Vehicle> vehicles = status.vaslGameInterface.getVehicles(hex);
            if (vehicles != null && !vehicles.isEmpty()) {
                // check if a vehicle hindrance has already been added at this range; if so, exit
                if (result.checkHindranceExistsAtThisRange(status.rangeToSource)) {
                    return false;
                }
                int hindrance = 0;
                for (Vehicle v: vehicles) {

                    // skip source/target hex
                    if(!hex.equals(status.sourceHex) && !hex.equals(status.targetHex)) {

                        // vehicle must be same elevation as both source and target
                        if(status.source.getAbsoluteHeight() == status.target.getAbsoluteHeight() &&
                                status.source.getAbsoluteHeight() == v.getLocation().getAbsoluteHeight()){

                            // no hindrance if up-slope or both units on hillocks (unless, in the later case, vehicle is also on hillock)
                            if(status.slopes || (status.startsOnHillock && status.endsOnHillock && status.crossingHillock == null)) {
                                return false;
                            }

                            // if vehicle in bypass the LOS must cross the bypassed hexside
                            if(v.getLocation().isCenterLocation() || v.getLocation().equals(hex.getNearestLocation(status.currentCol, status.currentRow))) {


                                // both source and target must have an LOS to the vehicle - only need to check once per hex DR Jan 2021
                                if(!insamehex) {
                                    LOSResult result1 = new LOSResult();
                                    LOSResult result2 = new LOSResult();
                                    LOS(status.source, status.useAuxSourceLOSPoint, v.getLocation(), false, result1, status.vaslGameInterface, status.illumGunFlash);
                                    LOS(status.target, status.useAuxTargetLOSPoint, v.getLocation(), false, result2, status.vaslGameInterface, status.illumGunFlash);
                                    if (!result1.isBlocked() && !result2.isBlocked()) {
                                        hindrance++;
                                    }
                                }
                            }
                        }
                    }
                    // check if blaze exists and if so cancel veh hindrance
                    if (hindrance > 0){
                        HashSet<Smoke> hexSmoke = status.vaslGameInterface.getSmoke(hex);
                        if (hexSmoke != null && !hexSmoke.isEmpty()) {
                            for (Smoke s: hexSmoke) {
                                if (s.getName().equals("Blaze")){
                                    hindrance = 0;
                                }
                            }

                        }
                    }
                }
                if(hindrance > 0) {
                    result.addVehicleHindrance(hex, hindrance, status.currentCol, status.currentRow);
                    if(result.isBlocked()){
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Applies hindrances to the LOS for OBA in the given hex
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkOBAHindranceRule(LOSStatus status, LOSResult result) {

        // check for OBA in current hex
        if(status.vaslGameInterface != null) {

            HashSet<OBA> obaList = status.vaslGameInterface.getOBA();
            if (obaList != null && !obaList.isEmpty()) {

                for (OBA oba: obaList) {
                    // dont add OBA Hindrance if SMOKE
                    if (oba.getName().contains("Sm ") || oba.getName().contains("WP")) {
                        // do nothing
                    }
                    // must be within the blast area
                    else if (oba.getisBarrage()) { //Barrage
                        Hex barrageHex;
                        // test four hexes from center hex on each side depending on rotation
                        String [] barragehexes = getBarrageHexes(oba);
                        for (int x =0; x <9; x++){
                            if (barragehexes[x] != null) {
                                barrageHex = getHex(barragehexes[x]);
                                if (barrageHex.equals(status.currentHex)) {
                                    if (addOBAHindranceAndCheckBlocked(result, oba, status)) {
                                        return true;
                                    }
                                    break;
                                }
                            }
                        }
                    }
                    else {  //FFE
                        if (range(status.currentHex, oba.getHex(), getMapConfiguration()) <= oba.getBlastAreaRadius()) {

                            // source or target are within the OBA
                            if (locationInOBA(status.source, oba) || locationInOBA(status.target, oba)) {
                                if (addOBAHindranceAndCheckBlocked(result, oba, status)) {return true;}
                            }
                            // source and target are within the OBA elevation
                            else if (status.source.getAbsoluteHeight() >= oba.getHex().getCenterLocation().getAbsoluteHeight() &&
                                    status.source.getAbsoluteHeight() < oba.getHex().getCenterLocation().getAbsoluteHeight() + oba.getBlastHeight() &&
                                    status.target.getAbsoluteHeight() >= oba.getHex().getCenterLocation().getAbsoluteHeight() &&
                                    status.target.getAbsoluteHeight() < oba.getHex().getCenterLocation().getAbsoluteHeight() + oba.getBlastHeight()) {

                                if (addOBAHindranceAndCheckBlocked(result, oba, status)) {return true;}
                            }
                            // OBA creates "blind hex"
                            else if (isBlindHex(status, oba.getBlastHeight())) {
                                if (addOBAHindranceAndCheckBlocked(result, oba, status)) {return true;}
                            }
                        }
                        else if (oba.getName().contains("Naval")){
                            String[] ffehexes = getAllAdjacentHexes(oba.getHex());
                            Hex[] nobahexes = status.vaslGameInterface.getExtraNobaHexes(oba.getRotation(), ffehexes);
                            if (status.currentHex.equals(nobahexes[0]) || status.currentHex.equals(nobahexes[1])){
                                if (addOBAHindranceAndCheckBlocked(result, oba, status)) {return true;}
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    private  boolean addOBAHindranceAndCheckBlocked(LOSResult result, OBA oba, LOSStatus status) {
        result.addOBAHindrance(oba, status.currentCol, status.currentRow);
        if (result.isBlocked()) {
            return true;
        }
        return false;
    }

    public String[] getBarrageHexes(OBA oba) {
        String[] barragearray = new String[9];
        barragearray[0] = oba.getHex().getName();
        Hex firstarmstartHex = oba.getHex(); Hex secondarmstartHex = oba.getHex();
        int otherhexside = oba.getHex().getOppositeHexside(oba.getRotation()-1);
        int hexside = 0; int secondhexside = 0;
        // ToDo - refactor after beta test
        switch (oba.getRotation()) {
            case 1:
                for (int x = 1; x < 5; x++) {
                    if (getAdjacentHex(firstarmstartHex, oba.getRotation()-1) != null) {
                        barragearray[x] = getAdjacentHex(firstarmstartHex, oba.getRotation() - 1).getName();
                        firstarmstartHex = getAdjacentHex(firstarmstartHex, oba.getRotation() - 1);
                    }
                    if (getAdjacentHex(secondarmstartHex, otherhexside) != null) {
                        barragearray[x+4] = getAdjacentHex(secondarmstartHex, otherhexside).getName();
                        secondarmstartHex = getAdjacentHex(secondarmstartHex, otherhexside);
                    }
                }
                break;
            case 2:
                if (oba.getName().contains("alt")){
                    for (int x = 1; x < 5; x++) {
                        if (x == 1 || x == 3){
                            hexside = 1; secondhexside = 3;
                        } else {
                            hexside = 0; secondhexside = 4;
                        }
                        if (getAdjacentHex(firstarmstartHex, hexside) != null) {
                            barragearray[x] = getAdjacentHex(firstarmstartHex, hexside).getName();
                            firstarmstartHex = getAdjacentHex(firstarmstartHex, hexside);
                        }
                        if (getAdjacentHex(secondarmstartHex, secondhexside) != null) {
                            barragearray[x+4] = getAdjacentHex(secondarmstartHex, secondhexside).getName();
                            secondarmstartHex = getAdjacentHex(secondarmstartHex, secondhexside);
                        }
                    }
                } else {
                    for (int x = 1; x < 5; x++) {
                        if (x == 1 || x == 3){
                            hexside = 0; secondhexside = 4;
                        } else {
                            hexside = 1; secondhexside = 3;
                        }
                        if (getAdjacentHex(firstarmstartHex, hexside) != null) {
                            barragearray[x] = getAdjacentHex(firstarmstartHex, hexside).getName();
                            firstarmstartHex = getAdjacentHex(firstarmstartHex, hexside);
                        }
                        if (getAdjacentHex(secondarmstartHex, secondhexside) != null) {
                            barragearray[x+4] = getAdjacentHex(secondarmstartHex, secondhexside).getName();
                            secondarmstartHex = getAdjacentHex(secondarmstartHex, secondhexside);
                        }
                    }
                }
                break;
            case 3:
                otherhexside = oba.getHex().getOppositeHexside(oba.getRotation()-2);
                for (int x = 1; x < 5; x++) {
                    if (getAdjacentHex(firstarmstartHex, oba.getRotation()-2) != null) {
                        barragearray[x] = getAdjacentHex(firstarmstartHex, oba.getRotation() - 2).getName();
                        firstarmstartHex = getAdjacentHex(firstarmstartHex, oba.getRotation() - 2);
                    }
                    if (getAdjacentHex(secondarmstartHex, otherhexside) != null) {
                        barragearray[x+4] = getAdjacentHex(secondarmstartHex, otherhexside).getName();
                        secondarmstartHex = getAdjacentHex(secondarmstartHex, otherhexside);
                    }
                }
                break;
            case 4:
                if (oba.getName().contains("alt")){
                    for (int x = 1; x < 5; x++) {
                        if (x == 1 || x == 3){
                            hexside = 2; secondhexside = 4;
                        } else {
                            hexside = 1; secondhexside = 5;
                        }
                        if (getAdjacentHex(firstarmstartHex, hexside) != null) {
                            barragearray[x] = getAdjacentHex(firstarmstartHex, hexside).getName();
                            firstarmstartHex = getAdjacentHex(firstarmstartHex, hexside);
                        }
                        if (getAdjacentHex(secondarmstartHex, secondhexside) != null) {
                            barragearray[x+4] = getAdjacentHex(secondarmstartHex, secondhexside).getName();
                            secondarmstartHex = getAdjacentHex(secondarmstartHex, secondhexside);
                        }
                    }
                } else {
                    for (int x = 1; x < 5; x++) {
                        if (x == 1 || x == 3){
                            hexside = 1; secondhexside = 5;
                        } else {
                            hexside = 2; secondhexside = 4;
                        }
                        if (getAdjacentHex(firstarmstartHex, hexside) != null) {
                            barragearray[x] = getAdjacentHex(firstarmstartHex, hexside).getName();
                            firstarmstartHex = getAdjacentHex(firstarmstartHex, hexside);
                        }
                        if (getAdjacentHex(secondarmstartHex, secondhexside) != null) {
                            barragearray[x+4] = getAdjacentHex(secondarmstartHex, secondhexside).getName();
                            secondarmstartHex = getAdjacentHex(secondarmstartHex, secondhexside);
                        }
                    }
                }
                break;
            case 5:
                otherhexside = oba.getHex().getOppositeHexside(oba.getRotation()-3);
                for (int x = 1; x < 5; x++) {
                    if (getAdjacentHex(firstarmstartHex, oba.getRotation()-3) != null) {
                        barragearray[x] = getAdjacentHex(firstarmstartHex, oba.getRotation() - 3).getName();
                        firstarmstartHex = getAdjacentHex(firstarmstartHex, oba.getRotation() - 3);
                    }
                    if (getAdjacentHex(secondarmstartHex,otherhexside) != null) {
                        barragearray[x+4] = getAdjacentHex(secondarmstartHex, otherhexside).getName();
                        secondarmstartHex = getAdjacentHex(secondarmstartHex, otherhexside);
                    }
                }
                break;
            case 6:
                if (oba.getName().contains("alt")){
                    for (int x = 1; x < 5; x++) {
                        if (x == 1 || x == 3){
                            hexside = 2; secondhexside = 0;
                        } else {
                            hexside = 3; secondhexside = 5;
                        }
                        if (getAdjacentHex(firstarmstartHex, hexside) != null) {
                            barragearray[x] = getAdjacentHex(firstarmstartHex, hexside).getName();
                            firstarmstartHex = getAdjacentHex(firstarmstartHex, hexside);
                        }
                        if (getAdjacentHex(secondarmstartHex, secondhexside) != null) {
                            barragearray[x+4] = getAdjacentHex(secondarmstartHex, secondhexside).getName();
                            secondarmstartHex = getAdjacentHex(secondarmstartHex, secondhexside);
                        }
                    }
                } else {
                    for (int x = 1; x < 5; x++) {
                        if (x == 1 || x == 3){
                            hexside = 3; secondhexside = 5;
                        } else {
                            hexside = 2; secondhexside = 0;
                        }
                        if (getAdjacentHex(firstarmstartHex, hexside) != null) {
                            barragearray[x] = getAdjacentHex(firstarmstartHex, hexside).getName();
                            firstarmstartHex = getAdjacentHex(firstarmstartHex, hexside);
                        }
                        if (getAdjacentHex(secondarmstartHex, secondhexside) != null) {
                            barragearray[x+4] = getAdjacentHex(secondarmstartHex, secondhexside).getName();
                            secondarmstartHex = getAdjacentHex(secondarmstartHex, secondhexside);
                        }
                    }
                }
                break;
            default:
                break;
        }
        return barragearray;
    }

    public String[] getAllAdjacentHexes(Hex passhex) {
        String[] adjarray = new String[7];
        adjarray[0] = passhex.getName();
        for (int x = 0; x < 6; x++) {
            try {
                adjarray[x + 1] = getAdjacentHex(passhex, x).getName();
            } catch (Exception e){
                adjarray[x + 1] = "offboard";
            }
        }
        return adjarray;
    }
    /**
     * @param location the location
     * @param oba the OBA counter
     * @return true if location is within the OBA
     */
    private boolean locationInOBA(Location location, OBA oba) {

        return  range(oba.getHex(), location.getHex(), getMapConfiguration()) <= oba.getBlastAreaRadius() &&
                location.getLevelInHex() >= oba.getHex().getCenterLocation().getLevelInHex() &&
                location.getLevelInHex() < oba.getHex().getCenterLocation().getLevelInHex() + oba.getBlastHeight();
    }

    /**
     * Ensures LOS leaves a building before unit in the same building at different elevations can see each other
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkBuildingRestrictionRule(LOSStatus status, LOSResult result, Terrain previousTerrain) {

        // blocked LOS leaving a building?
        // code added by DR for Rooftops, which are created at full level and need to be at lower level for LOS purposes
        int rooftopadj=0;
        int rangetest=0;
        Hex rangehex=null;
        if(status.source.getTerrain().isRooftop() && status.source.getLevelInHex() !=1) {
            rooftopadj=-1;
            rangehex=status.sourceHex;
        }
        if (status.target.getTerrain().isRooftop()&& status.target.getLevelInHex() !=1) {
            rooftopadj=-1;
            rangehex=status.targetHex;
        }

        if (!status.LOSLeavesBuilding && !status.currentHex.equals(status.sourceHex)) {
            if (status.currentTerrain.isBuildingTerrain()) {  // LOS is within a non-factory building; not same hex
                // DR added code to handle split level buildings
                if (!(status.sourceElevation > status.currentTerrainHgt + status.groundLevel)) {
                    if (status.sourceElevation != status.targetElevation) {
                        status.reason = "LOS must leave the building before leaving the source hex to see a location with a different elevation (A6.8 Example 2)";
                        status.blocked = true;
                        result.setBlocked(status.currentCol, status.currentRow, status.reason);
                        return true;
                    }
                }
            }
            else if (!status.LOSLeavesBuilding && (status.target.getTerrain().isFactoryTerrain() | status.source.getTerrain().isFactoryTerrain())  ) {  //LOS is within a factory
                // no rooftop LOS if source/target are not in same hex (unless current hex is roofless or first roofed hex)
                if(!status.sourceHex.equals(status.targetHex)) {  //same-hex LOS is ok in factory
                    if(status.LOSis60Degree || status.LOSisHorizontal) {  //need one of the adjacent hexes to be roofless
                        if(status.rangeToSource % 2 ==0){ // at even range do normal hex change
                            return isRooftopLOSBlocked(status.currentHex, status.currentTerrain, status.currentTerrainHgt, status, result, rooftopadj);
                        }
                        else {  // range is odd so need one of the adjacent hexes to be roofless

                            if (!isRooftopLOSBlocked(status.currentHex, status.currentTerrain, status.currentTerrainHgt, status, result, rooftopadj)) {
                                return false;  // if first hex is roofless then LOS not blocked
                            }
                            else {  //need to check if second hex is roofless
                                if(rangehex !=null) {
                                    status.reason = "";  //reset variables
                                    status.blocked = false;
                                    result.resetreportingonly();
                                    int firstsidetest = result.sourceExitHexspine + 1;
                                    int secondsidetest = result.sourceExitHexspine + 4;
                                    if (firstsidetest > 5) {
                                        firstsidetest -= 6;
                                    }
                                    if (secondsidetest > 5) {
                                        secondsidetest -= 6;
                                    }

                                    int hexsidetouched=status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow));
                                    if(hexsidetouched==firstsidetest){
                                        Hex testhex = getAdjacentHex(status.currentHex, firstsidetest);
                                        return isRooftopLOSBlocked(testhex, testhex.getCenterLocation().getTerrain(), testhex.getCenterLocation().getTerrain().getHeight(), status, result, rooftopadj);
                                    }
                                    else if(hexsidetouched==secondsidetest){
                                        Hex testhex = getAdjacentHex(status.currentHex, secondsidetest);
                                        return isRooftopLOSBlocked(testhex, testhex.getCenterLocation().getTerrain(), testhex.getCenterLocation().getTerrain().getHeight(), status, result, rooftopadj);
                                    }
                                    else {
                                        return false;
                                    }

                                }
                                return true;

                            }
                        }
                    }
                    else {
                        return isRooftopLOSBlocked(status.currentHex, status.currentTerrain, status.currentTerrainHgt, status, result, rooftopadj);
                    }
                }
            }
        }
        return false;
    }

    /**
     * Checks LOS from a rooftop location; added by DR
     * @return true if the LOS is blocked
     */
    private boolean isRooftopLOSBlocked(Hex passcurrentHex, Terrain passcurrentTerrain, int passcurrentTerrainHgt, LOSStatus status, LOSResult result, int rooftopadj) {
        if(passcurrentTerrain.getName().contains("Rubble")){ return false;} // Rubble eliminates rooftop
        if ((status.source.getTerrain().isRooftop() && !status.target.getTerrain().isRooftop()) &&  //LOS is from rooftop down
                (!passcurrentHex.getCenterLocation().getTerrain().isRoofless() && (!passcurrentHex.equals(status.targetHex) || (passcurrentHex.equals(status.targetHex) && status.range==1)))) {
            //each hex (except source and target) along LOS must be roofless; if not LOS blocked
            status.reason = "LOS from/to Factory Rooftop within Factory only exists in same hex ground level location (B23.87)";
            status.blocked = true;
            result.setBlocked(status.currentCol, status.currentRow, status.reason);
            return true;
        } else if ((status.target.getTerrain().isRooftop() && !status.source.getTerrain().isRooftop()) &&  // LOS is up to rooftop
                ((!passcurrentHex.getCenterLocation().getTerrain().isRoofless() && status.rangeToSource==1 && !status.sourceHex.getCenterLocation().getTerrain().isRoofless()) ||
                        (!passcurrentHex.getCenterLocation().getTerrain().isRoofless() &&  !passcurrentHex.equals(status.targetHex) && (passcurrentTerrainHgt+ passcurrentTerrain.getHeight() >= status.targetElevation + rooftopadj)))) { // status.rangeToTarget == 1)
            //each hex (except source and target) along LOS must be roofless; if not LOS blocked
            //unless target is higher than factory rooftop; first hex must still be roofless - this will handle some LOS that leaves factory - NOT GOOD BUT . . .

            // need to test los along hexspine

            if (status.rangeToSource==1) {
                status.reason = "LOS must leave the building before leaving the source hex to see a location with a different elevation (A6.8 Example 2)";
            }
            else {
                status.reason = "LOS from/to Factory Rooftop within Factory only exists in same hex ground level location (B23.87)";
            }
            status.blocked = true;
            result.setBlocked(status.currentCol, status.currentRow, status.reason);
            return true;
        }
        return false;
    }

    /**
     * Ensures the NVR range restrictions (including illumination) are met
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkNVRRule(LOSStatus status, LOSResult result) {
        ScenInfo scenarioInfo = GetScenarioInfo();
        boolean isNight = scenarioInfo.getNightvalue().contains("Yes");
        if(isNight) {
            int nvr = scenarioInfo.getNvrvalue();
            if (status.rangeToSource > nvr) {
                if (!targetisIlluminatedOrInGunflash(status)) {
                    status.reason = "Range is greater than NVR (E1.101)";
                    status.blocked = true;
                    result.setBlocked(status.currentCol, status.currentRow, status.reason);
                    return true;
                }
            } else if (sourceisIlluminated(status)){
                if (!targetisIlluminatedOrInGunflash(status)) {
                    status.reason = "Source is illuminated; target is not (E1.101)";
                    status.blocked = true;
                    result.setBlocked(status.currentCol, status.currentRow, status.reason);
                    return true;
                }
            }
        }
        return false;
    }

    private ScenInfo GetScenarioInfo()
    {
        return GameModule.getGameModule().getComponentsOf(ScenInfo.class).iterator().next();
    }

    /**
     * tests if the given hex is (a) Illuminated or (b) in a Gunflash hex and therefore visible beyond NVR
     * @param
     * @return
     */
    private boolean targetisIlluminatedOrInGunflash(LOSStatus status){

        //status.illumGunFlash.illumRoundList.forEach(irmap -> {
        //    irmap.forEach((key, value) -> System.out.println(key + " : " + value));
        //});
        // IR test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> illumRounditem : status.illumGunFlash.illumRoundList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : illumRounditem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.targetHex, key, getMapConfiguration()) <= 6) {
                    return true;
                }
            }
        }
        // starshell test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> starshellitem : status.illumGunFlash.starshellList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : starshellitem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.targetHex, key, getMapConfiguration()) <= 3) {
                    return true;
                }
            }
        }
        // flame test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> flameitem : status.illumGunFlash.flameList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : flameitem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.targetHex, key, getMapConfiguration()) == 0) {
                    return true;
                }
            }
        }
        // blaze test
        //ToDo add proper range test (2x number of levels
        for  (java.util.Map<Hex, IllumGunFlashMetadata> blazeitem : status.illumGunFlash.blazeList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : blazeitem.entrySet()) {
                Hex key = entry.getKey();
                //String name = String.valueOf(entry.getValue().getRange());
                int range = entry.getValue().getName().contains("2-level") ? 4 : 2;
                if (range(status.targetHex, key, getMapConfiguration()) <= range) {
                    return true;
                }
            }
        }
        // tripflare test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> tripflareitem : status.illumGunFlash.tripflareList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : tripflareitem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.targetHex, key, getMapConfiguration()) <= 1) {
                    return true;
                }
            }
        }
        // gunflash test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> gunflashitem : status.illumGunFlash.gunflashList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : gunflashitem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.targetHex, key, getMapConfiguration()) <= 0) {
                    return true;
                }
            }
        }

        // searchlight test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> illumBeamitem : status.illumGunFlash.searchlightList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : illumBeamitem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.targetHex, key, getMapConfiguration()) <= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean sourceisIlluminated (LOSStatus status){
        // IR test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> illumRounditem : status.illumGunFlash.illumRoundList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : illumRounditem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.sourceHex, key, getMapConfiguration()) <= 6) {
                    return true;
                }
            }
        }
        // starshell test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> starshellitem : status.illumGunFlash.starshellList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : starshellitem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.sourceHex, key, getMapConfiguration()) <= 3) {
                    return true;
                }
            }
        }
        // flame test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> flameitem : status.illumGunFlash.flameList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : flameitem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.sourceHex, key, getMapConfiguration()) == 0) {
                    return true;
                }
            }
        }
        // blaze test
        //ToDo add proper range test (2x number of levels
        for  (java.util.Map<Hex, IllumGunFlashMetadata> blazeitem : status.illumGunFlash.blazeList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : blazeitem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.sourceHex, key, getMapConfiguration()) <= 2) {
                    return true;
                }
            }
        }
        // tripflare test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> tripflareitem : status.illumGunFlash.tripflareList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : tripflareitem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.sourceHex, key, getMapConfiguration()) <= 1) {
                    return true;
                }
            }
        }

        // searchlight test
        for  (java.util.Map<Hex, IllumGunFlashMetadata> illumBeamitem : status.illumGunFlash.searchlightList) {
            for (java.util.Map.Entry<Hex, IllumGunFlashMetadata> entry : illumBeamitem.entrySet()) {
                Hex key = entry.getKey();
                if (range(status.sourceHex, key, getMapConfiguration()) <= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Ensures the elevation/range restriction for source/target IN a depression are met
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkDepressionRule(LOSStatus status, LOSResult result) {

        // this method revised entirely by DR
        double sourceadj=0;
        double targetadj=0;

        if(status.source.getTerrain().isRooftop() && status.source.getLevelInHex() !=1) {
            sourceadj=-0.5;
        }
        if(status.target.getTerrain().isRooftop() && status.target.getLevelInHex() !=1) {
            targetadj=-0.5;
        }
        boolean test1 = false;
        boolean test2=false;
        double finalSourceElevation=status.sourceElevation + sourceadj;
        double finalTargetElevation=status.targetElevation + targetadj;

        // LOS must leave a depression?
        // restricted by exiting a depression? (checked in all hexes)
        if (status.exitsSourceDepression) {
            // special case for bridges
            int currentHexBaseHeight=status.currentHex.getBaseLevelofHex();
            boolean currentHexIsDepressionTerrain= status.currentHex.isDepressionTerrain();
            if (status.currentHex.getCenterLocation().getTerrain().isBridge() ){
                currentHexIsDepressionTerrain=true;
                currentHexBaseHeight=currentHexBaseHeight-1;
            }
            test1= (status.rangeToTarget > (finalTargetElevation - finalSourceElevation) &&  // elevation is not => range from current hex to target
                    !status.currentHex.equals(status.targetHex)   &&  //  current Hex is not target
                    (!(currentHexIsDepressionTerrain && ((status.groundLevel == currentHexBaseHeight || finalSourceElevation >= status.groundLevel) || (losCrossingBridgeDepiction(status) && !(exitsByRoadHexside(status)))) ) && // current Hex is not a depression hex or it is and ground level is not at base level (outside of depression depliction) and not in special area
                            !(!currentHexIsDepressionTerrain && status.groundLevel <= finalSourceElevation)) );  // current Hex is a depression hex or it is not and base height is not equal or lower to source height
            if (test1){
                if (status.range==1 && status.exitsDepressionTerrainHexside()) { test1=false;}  // if adjacent hexes across depression hexside then LOS is not blocked
                if (finalTargetElevation - finalSourceElevation ==0 &&  //  LOS is same level
                        !status.currentHex.equals(status.targetHex) &&   //  current Hex is not target
                        ((currentHexIsDepressionTerrain && (status.groundLevel == currentHexBaseHeight || (losCrossingBridgeDepiction(status) && !(exitsByRoadHexside(status))))) ||  // current los follows depression depiction
                                (!currentHexIsDepressionTerrain && status.groundLevel<=finalTargetElevation)) ) { // current Hex is not a non depression hex at same level as target/source
                    test1=false;
                }
                if (specialtestDepressionGroundLevelOnExit(status)) {test1=false;}
            }
            if (!test1) {
                test2= (status.rangeToTarget==1 && //
                        (currentHexIsDepressionTerrain  && !(status.groundLevel == currentHexBaseHeight || (finalSourceElevation >= status.groundLevel || finalTargetElevation > status.groundLevel)) && !(losCrossingBridgeDepiction(status) && !(exitsByRoadHexside(status))) ) && // current Hex is not a depression hex or it is and ground level is not at base level (outside of depression depliction)
                        status.targetHex.getHexCenter().distance(status.currentCol, status.currentRow) > status.targetHex.getHexCenter().distance(status.currentHex.getHexCenter().getX(), status.currentHex.getHexCenter().getY()) );
            }
            if (!test1 && !test2) {
                if (status.currentHex.equals(status.sourceHex) && status.currentTerrain.isCliff()) {
                    if (checkBlindHexRule(status, result)) {
                        return true;
                    }
                }
            }

            if (test1 || test2) {
                status.blocked = true;
                status.reason = "Exits depression before range/elevation restrictions are satisfied (A6.3)";
                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                return true;
            }
            if (status.exitHexsideIsCrest() && (status.LOSis60Degree || status.LOSisHorizontal) && finalSourceElevation >= finalTargetElevation && !(status.source.getTerrain().isBridge())) {
                status.blocked = true;
                status.reason = "Exits Crest Line - Depression hexside at vertex (B19.51)";
                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                return true;
            }
        }

        // LOS must enter a depression?
        if (status.entersTargetDepression) {
            // special case for bridges
            int currentHexBaseHeight=status.currentHex.getBaseLevelofHex();
            boolean currentHexIsDepressionTerrain= status.currentHex.isDepressionTerrain();
            if (status.currentHex.getCenterLocation().getTerrain().isBridge() ){
                currentHexIsDepressionTerrain=true;
                currentHexBaseHeight=currentHexBaseHeight-1;
            }
            test1= (status.rangeToSource > (finalSourceElevation - finalTargetElevation) && // elevation is not => range from source to current Hex
                    !status.currentHex.equals(status.sourceHex)  && //  current Hex is not source
                    (!(currentHexIsDepressionTerrain  && ((status.groundLevel == currentHexBaseHeight || finalTargetElevation >= status.groundLevel) || (losCrossingBridgeDepiction(status) && !(entersByRoadHexside(status)) ))  ) && // current Hex is not a depression hex or it is and ground level is not at base level (outside of depression depliction)
                            !(!currentHexIsDepressionTerrain  && status.groundLevel <= finalTargetElevation)) );  // current Hex is a depression hex or it is not and base height is not equal or lower to source height
            if (test1) {
                if (status.range == 1 && status.exitsDepressionTerrainHexside()) {test1 = false;}
                if (finalSourceElevation - finalTargetElevation == 0 &&  //  LOS is same level
                        !status.currentHex.equals(status.sourceHex)  && //  current Hex is not source
                        ((currentHexIsDepressionTerrain  && (status.groundLevel == currentHexBaseHeight || (losCrossingBridgeDepiction(status) && !(entersByRoadHexside(status)))  )) ||  // current los follows depression depiction
                                (!currentHexIsDepressionTerrain  && status.groundLevel <= finalTargetElevation))) {  // current Hex is not a non depression hex at same level as target/source
                    test1=false;
                }
                if (specialtestDepressionGroundLevelOnEntry(status)) {test1=false;}

            }
            if (!test1) {
                test2= (status.rangeToSource==1 && //
                        (currentHexIsDepressionTerrain  && !(status.groundLevel == currentHexBaseHeight || (finalTargetElevation >= status.groundLevel || finalSourceElevation > status.groundLevel)) && !(losCrossingBridgeDepiction(status) && !(entersByRoadHexside(status))) ) && // current Hex is not a depression hex or it is and ground level is not at base level (outside of depression depliction)
                        status.sourceHex.getHexCenter().distance(status.currentCol, status.currentRow) > status.sourceHex.getHexCenter().distance(status.currentHex.getHexCenter().getX(), status.currentHex.getHexCenter().getY()) );
            }

            if (!test1 && !test2) {
                if (status.currentHex.equals(status.targetHex) && status.currentTerrain.isCliff()) {
                    if (checkBlindHexRule(status, result)) {
                        return true;
                    }
                }
            }

            if (test1 || test2) {
                status.blocked = true;
                status.reason = "Does not enter depression while range/elevation restrictions are satisfied (A6.3)";
                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                return true;
            }
            if (status.enterHexsideIsCrest() && (status.LOSis60Degree || status.LOSisHorizontal) && finalTargetElevation >= finalSourceElevation && !(status.target.getTerrain().isBridge())) {
                status.blocked = true;
                status.reason = "Enters Crest Line - Depression hexside at vertex (B19.51)";
                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                return true;
            }
        }
        return false;
    }


    // special tests for LOS into/out of first depression (ignore ground level between target/source and depression hex center DR 2017
    // return true if can ignore non-depression ground level
    // return false if non-depression ground level impacts LOS
    private boolean specialtestDepressionGroundLevelOnEntry (LOSStatus status) {
        if (status.rangeToSource !=1) {return false;}
        if (status.sourceElevation <= status.currentHex.getBaseLevelofHex()) {return false;}
        if(status.currentHex.isDepressionTerrain() &&
                status.sourceHex.getHexCenter().distance(status.currentCol, status.currentRow)  < status.sourceHex.getHexCenter().distance(status.currentHex.getHexCenter().getX(), status.currentHex.getHexCenter().getY())) {
            return true;
        }
        return false;
    }
    private boolean specialtestDepressionGroundLevelOnExit (LOSStatus status) {
        if (status.rangeToTarget != 1) {return false;}
        if (status.targetElevation <= status.currentHex.getBaseLevelofHex()) {return false;}
        if (status.currentHex.isDepressionTerrain() &&
                status.targetHex.getHexCenter().distance(status.currentCol, status.currentRow)  < status.targetHex.getHexCenter().distance(status.currentHex.getHexCenter().getX(), status.currentHex.getHexCenter().getY())) {
            return true;
        }
        return false;
    }
    // added by DR as part of depression changes
    private boolean losCrossingBridgeDepiction( LOSStatus status) {
        if (status.currentTerrain.isBridge()) {return true;}
        if (status.currentTerrain.isRoad()) {return true;}
        return false;
    }
    // added by DR as part of depression changes
    private boolean entersByRoadHexside(LOSStatus status) {
        if (status.LOSis60Degree || status.LOSisHorizontal) {return false;}
        if (status.previousHex== null) {return false;}
        for (int x = 0; x < 6; x++) {
            if(getAdjacentHex(status.currentHex,x) !=null) {
                if (getAdjacentHex(status.currentHex, x).equals(status.previousHex)) {
                    if (status.currentHex.getHexsideLocation(x).getTerrain().isRoad()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
    // added by DR as part of depression changes
    private boolean exitsByRoadHexside(LOSStatus status) {
        if (status.LOSis60Degree || status.LOSisHorizontal) {return false;}
        HashSet<Integer> sidecrossed= status.getHexsideCrossed(status.currentHex);
        Iterator<Integer> i = sidecrossed.iterator();
        if(i.hasNext()) {
            int testforRoadhexside = i.next();
            if (status.currentHex.getHexsideLocation(testforRoadhexside).getTerrain().isRoad()) {return true;}
        }
        return false;
    }

    private boolean losFollowsDepression(LOSStatus status, double sourceadj, double targetadj, boolean newequalsprevioushex) {
        int rangeadj = 0;
        if (status.exitsSourceDepression && !newequalsprevioushex) {  //LOS leaves a depression and we are in a different hex than previously tested
            // LOS cannot follow along a depression if it is along hexside
            if (!(status.LOSisHorizontal) && !(status.LOSis60Degree)) {
                // get the Location closest to the point being tested
                Location testlocation=status.currentHex.getNearestLocation(status.currentCol, status.currentRow);
                // test that target is higher - LOS must leave depression at some point
                if (status.targetElevation + targetadj > status.sourceElevation+ sourceadj) {
                    // get the hexsides crossed by the lost, both entry and exit of current hex
                    HashSet<Integer> testhexsides = status.getHexsideCrossed(status.currentHex);
                    // handle possible error
                    if (testhexsides != null && !testhexsides.isEmpty()) {
                        // for each of the entry/exit hexesides test if matches location nearest to point being tested
                        for (Integer hexside : testhexsides) {
                            if (status.currentHex.getHexsideLocation(hexside).equals(testlocation)) {
                                // if hexside being crossed is depression/water need to test further
                                if (status.currentHex.getHexsideLocation(hexside).isDepressionTerrain() | status.currentHex.getHexsideLocation(hexside).getTerrain().isWaterTerrain()) {
                                    rangeadj = status.rangeToSource - 1;
                                    return (!((status.targetElevation +targetadj) - (status.sourceElevation+ sourceadj) >= status.rangeToSource - rangeadj) ? false : true);
                                }
                            }
                        }
                    }
                }
            }
        }
        if (status.entersTargetDepression && !newequalsprevioushex) { //LOS enters a depression and we are in a different hex than previously tested
            // LOS cannot follow along a depression if it is along hexside
            if (!(status.LOSisHorizontal) && !(status.LOSis60Degree)) {
                // get the Location closest to the point being tested
                Location testlocation=status.currentHex.getNearestLocation(status.currentCol, status.currentRow);
                // test that source is higher - LOS must enter depression at some point
                if ((status.sourceElevation + sourceadj > status.targetElevation + targetadj) && !(status.currentHex.equals(status.targetHex))) {
                    // get the hexsides crossed by the lost, both entry and exit of current hex
                    HashSet<Integer> testhexsides = status.getHexsideCrossed(status.currentHex);
                    // handle possible error
                    if (testhexsides != null && !testhexsides.isEmpty()) {
                        // for each of the entry/exit hexesides test if matches location nearest to point being tested
                        for (Integer hexside : testhexsides) {
                            if (!status.currentHex.getHexsideLocation(hexside).equals(testlocation)) {
                                // if hexside being crossed is depression/water need to test further
                                if (status.currentHex.getHexsideLocation(hexside).isDepressionTerrain() | status.currentHex.getHexsideLocation(hexside).getTerrain().isWaterTerrain()) {
                                    rangeadj = status.rangeToSource - 1;
                                    return (!((status.sourceElevation + sourceadj) - (status.targetElevation + targetadj) >= status.rangeToSource - rangeadj) ? false : true);
                                }
                            }
                        }
                    }
                }
            }
        }
        return false;
    }
    /**
     * Checks nuances for hexside terrain
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean  checkHexsideTerrainRule(LOSStatus status, LOSResult result) {

        // do not apply when starting/ending on hillock - in hillock rule
        if(status.startsOnHillock || status.endsOnHillock) {
            return false;
        }
        // code added by DR to deal with cellars
        double sourceadj=0;
        double targetadj=0;
        if(status.source.getTerrain().isCellar()) {
            sourceadj=+1;
        }
        if(status.target.getTerrain().isCellar()) {
            targetadj=+1;
        }
        if(status.source.getTerrain().getName().contains("Railroad, Embankment")) {
            sourceadj=+0.5;
        }
        if(status.target.getTerrain().getName().contains("Railroad, Embankment")) {
            targetadj=+0.5;
        }
        // rowhouse/factory wall?
        if (status.currentTerrain.isRowhouseFactoryWallOrBreach()) {
            // code added by DR to deal with factory fire along/across Factory wall hexside
            if (checkRowhouseFactoryWallAndBreach(status, result)) {
                status.reason = "Cannot see through rowhouse/factory wall (B23.71/O5.31)";
                status.blocked = true;
                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                return true;
            }
            else {
                return false;
            }
        }

        else {

            // target elevation must > source if in entrenchment
            // up down arrows will allow LOS source/target to be set to an entrenchment 'location'
            if (status.source.getTerrain().isEntrenchmentTerrain() && !status.currentTerrain.getName().equals("Dune, Crest Low"))  {

                if (status.range > 1 && status.targetElevation <= status.sourceElevation) {

                    status.blocked = true;
                    status.reason = "Unit in entrenchment cannot see over hexside terrain to non-adjacent lower target (B27.2)";
                    result.setBlocked(status.currentCol, status.currentRow, status.reason);
                    return true;
                }

            }
            else if (status.target.getTerrain().isEntrenchmentTerrain() && !status.currentTerrain.getName().equals("Dune, Crest Low")) {

                if (status.range > 1 && status.targetElevation >= status.sourceElevation) {

                    status.blocked = true;
                    status.reason = "Cannot see non-adjacent unit in higher elevation entrenchment over hexside terrain (B27.2)";
                    result.setBlocked(status.currentCol, status.currentRow, status.reason);
                    return true;
                }
            }
            // code added by DR to handle cellars
            else if (status.source.getTerrain().isCellar()) {
                if (status.range !=1 && status.rangeToSource != 1 && status.targetElevation + targetadj <= status.sourceElevation+sourceadj) {

                    status.blocked = true;
                    status.reason = "Unit in cellar cannot see over hexside terrain to non-adjacent target (O6.3)";
                    result.setBlocked(status.currentCol, status.currentRow, status.reason);
                    return true;
                }
            }
            else if (status.target.getTerrain().isCellar()) {
                if (status.range != 1 && status.rangeToTarget != 1 && status.targetElevation+targetadj >= status.sourceElevation + sourceadj) {

                    status.blocked = true;
                    status.reason = "Unit in cellar cannot be seen over hexside terrain by non-adjacent target (O6.3)";
                    result.setBlocked(status.currentCol, status.currentRow, status.reason);
                    return true;
                }
            }
            else {

                // should we ignore the hexside terrain?
                boolean ignore =
                            isIgnorableHexsideTerrain(status.sourceHex, status.currentHex.getNearestLocation(status.currentCol, status.currentRow), status.result.getSourceExitHexspine(), status) ||
                                    isIgnorableHexsideTerrain(status.targetHex, status.currentHex.getNearestLocation(status.currentCol, status.currentRow), status.result.getTargetEnterHexspine(), status);

                if (!ignore) {

                    // check bocage and partialorchard
                    if (BOCAGE.equals(status.currentTerrain.getName())) {

                        // always blocks if...
                        if (//higher than both source/target
                                (status.groundLevel + status.currentTerrainHgt > status.sourceElevation &&
                                        status.groundLevel + status.currentTerrainHgt > status.targetElevation) ||
                                        //same height as both source/target, but 1/2 level
                                        (status.groundLevel + status.currentTerrainHgt == status.sourceElevation &&
                                                status.groundLevel + status.currentTerrainHgt == status.targetElevation &&
                                                status.currentTerrain.isHalfLevelHeight()) ||
                                        //same height as higher source/target, but other is lower
                                        (status.groundLevel + status.currentTerrainHgt == Math.max(status.sourceElevation, status.targetElevation) &&
                                                status.groundLevel + status.currentTerrainHgt > Math.min(status.sourceElevation, status.targetElevation)) &&
                                                !status.slopes
                                ) {

                            status.reason = "Cannot see through/over bocage (B9.52)";
                            status.blocked = true;
                            result.setBlocked(status.currentCol, status.currentRow, status.reason);
                            return true;
                        }

                        // otherwise check for blind hexes
                        else if (isBlindHex(status, status.currentTerrainHgt)) {

                            status.reason = "Source or Target location is in a blind hex (B9.52)";
                            status.blocked = true;
                            result.setBlocked(status.currentCol, status.currentRow, status.reason);
                            return true;
                        }
                    } else if(PARTIALORCHARD.equals(status.currentTerrain.getName())){
                        //same height as source/target, but other is higher; or lower than both - no Block or Hind
                        if((status.groundLevel + status.currentTerrainHgt < Math.max(status.sourceElevation + sourceadj, status.targetElevation + targetadj) &&
                                status.groundLevel + status.currentTerrainHgt <= Math.min(status.sourceElevation + sourceadj, status.targetElevation + targetadj))){
                            return false;
                        }
                        //higher than both source/target - Hind
                        else if (status.groundLevel == status.sourceElevation && status.groundLevel == status.targetElevation){
                            // add hindrance unless range is 1
                            if (status.range > 1) {
                                if (addHindranceHex(status, result)) {
                                    return true;
                                }
                            }
                        }
                        //same height as higher source/target, but other is lower
                        else //if ((status.groundLevel + status.currentTerrainHgt == Math.max(status.sourceElevation, status.targetElevation) &&
                            //status.groundLevel + status.currentTerrainHgt > Math.min(status.sourceElevation, status.targetElevation)) && !status.slopes)
                        {
                            // otherwise check for blind hexes
                            if (isBlindHex(status, status.currentTerrainHgt)) {
                                status.reason = "Source or Target location is in a blind hex (B14.2)";
                                status.blocked = true;
                                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                return true;
                            }
                        }

                        /*// otherwise check for blind hexes
                        else if (isBlindHex(status, status.currentTerrainHgt)) {

                            status.reason = "Source or Target location is in a blind hex (B14.2)";
                            status.blocked = true;
                            result.setBlocked(status.currentCol, status.currentRow, status.reason);
                            return true;
                        }*/
                    }

                    // on the same level?
                    else if ((status.groundLevel == status.sourceElevation + sourceadj) && (status.groundLevel == status.targetElevation + targetadj) && !status.slopes) {

                        status.blocked = true;
                        status.reason = "Intervening hexside terrain (B9.2)";
                        result.setBlocked(status.currentCol, status.currentRow, status.reason);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Applies blind-hex restrictions; also adds hindrances for out-of-season orchards that would create a "blind hex"
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkBlindHexRule(LOSStatus status, LOSResult result) {
        // code added by DR to deal with cellars
        double sourceadj=0;
        double targetadj=0;
        Hex rangehex=null;
        if(status.source.getTerrain().isCellar()) {
            sourceadj=+1;
        }
        if(status.target.getTerrain().isCellar()) {
            targetadj=+1;
        }
        if(status.source.getTerrain().isRooftop() && status.source.getLevelInHex() !=1) {
            sourceadj=-0.5;
            rangehex=status.sourceHex;
        }
        if(status.target.getTerrain().isRooftop() && status.target.getLevelInHex() !=1) {
            targetadj=-0.5;
            rangehex=status.targetHex;
        }
        // special case when LOS is up-slope or on hillock
        if (status.groundLevel + status.currentTerrainHgt == Math.max(status.sourceElevation + sourceadj, status.targetElevation+ targetadj) &&
                status.groundLevel + status.currentTerrainHgt >  Math.min(status.sourceElevation + sourceadj, status.targetElevation + targetadj)) {

            // can ignore this rule for slopes/hillocks unless blind hex
            if((status.startsOnHillock || status.slopes) && isBlindHex(status, status.currentTerrainHgt)) {
                status.reason = "Source or Target location is in a blind hex from an up-slope location (F2.3)";
                status.blocked = true;
                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                return true;
            }
        }

        // special case for bocage - blind hexes checked in hexside rule
        if(BOCAGE.equals(status.currentTerrain.getName())){
            return false;
        }
        // special case for cliffs - need to trigger blind hex check unless LOS is along hexside DR
        if ((status.currentTerrain.isCliff()) || (status.groundLevel + status.currentTerrainHgt > Math.min(status.sourceElevation + sourceadj, status.targetElevation + targetadj) &&
                status.groundLevel + status.currentTerrainHgt < Math.max(status.sourceElevation + sourceadj, status.targetElevation + targetadj)
                )) {

            // perform cliff hexside test
            //  false and -99 are default values when no cliff present or no ajustment required; adjustment reflects lower terrain when LOS along cliff hexside
            int cliffHexsideTerrainHeightadjustment=-99; boolean cliffalonghexsideinthishex = false;
            if(status.LOSis60Degree || status.LOSisHorizontal) {  //need hexside to be cliff
                if (status.rangeToSource % 2 != 0) { // at odd range check for cliff
                    int x = getHexsideWhenLOSAlongHexside(status);
                    // if cliff then check if hex with lower terrain block
                    if(x !=-1 && status.currentHex.getHexsideLocation(x).getTerrain().isCliff()) {
                        //set cliffalonghexside variable - no block even if adjoining cliff
                        cliffalonghexsideinthishex = true;
                        Hex temp = getAdjacentHex(status.currentHex, x);
                        // ignore any source/target hex
                        if(!temp.equals(status.sourceHex) && !temp.equals(status.targetHex)){
                            cliffHexsideTerrainHeightadjustment= Math.min(status.currentHex.getBaseLevelofHex(), temp.getBaseLevelofHex());
                        }
                    }
                }
            }
            // test if cliff hexside is part of source; if so, ignore
            boolean isCliffHexside = false;
            if(status.currentTerrain.isCliff()){
                isCliffHexside= true;
                for (int x=0; x<2; x++){
                    if(x != -1) {
                        if (getAdjacentHex(status.sourceHex, status.sourceExitHexsides[x]).equals(status.currentHex)) {
                            Location oppositeLocation = status.currentHex.getHexsideLocation(Hex.getOppositeHexside(status.sourceExitHexsides[x]));
                            if (oppositeLocation.getTerrain().isCliff() &&
                                // need to check if the los point (x,y) is actually in this location
                                oppositeLocation.getEdgeCenterPoint().distance(status.currentCol, status.currentRow)  < status.currentHex.getHexCenter().distance(status.currentCol, status.currentRow)) {
                                isCliffHexside = false;
                                break;
                            }
                        }
                    }
                }

            }; //.nearestHexsideIsCliff(status.currentCol, status.currentRow, status, result);

            if (isBlindHex(status, status.currentTerrainHgt, isCliffHexside, cliffHexsideTerrainHeightadjustment)) {

                // blocked if terrain is obstacle and not hexsides such as Rowhouse or Interior Factory Walls (handled in checkHexsideTerrainRule) DR
                if ((status.currentTerrain.isLOSObstacle() && !status.currentTerrain.isHexsideTerrain()) || (status.currentTerrain.isOutsideFactoryWall()) ) {
                    // handle special cases; if obstacle is roofless (and not outside factory wall ) then not blocked
                    if(!status.currentHex.getCenterLocation().getTerrain().isRoofless() || (status.currentTerrain.isOutsideFactoryWall())) {
                        //  another special case, ignore inherent terrain that is not the same as center location
                        if (!status.currentTerrain.isInherentTerrain() || (status.currentHex.getCenterLocation().getTerrain().equals(status.currentTerrain)) || (status.currentTerrainfromCounter)) {
                            // now block if LOS is not along hexside or if obstacle is not a building
                            if ((status.LOSis60Degree || status.LOSisHorizontal) && status.currentTerrain.isBuilding()) {
                                //need one of the adjacent hexes to be roofless; if no adjacent hex (range is 2 from target) or if obstacle is outside factory wall then blind hex; if range is 1 from target and los is to vertex then blocked
                                if ((status.rangeToTarget % 2 == 0 || (status.rangeToTarget % 2 != 0 && !status.target.isCenterLocation())) || status.currentTerrain.isOutsideFactoryWall() ) {
                                    status.reason = "Source or Target location is in a blind hex (A6.4)";
                                    status.blocked = true;
                                    result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                    return true;
                                } else { // range is odd so need to check if one of the adjacent hexes is roofless, currentHex isn't or wouldn't be here
                                    // so need to check if second hex is roofless
                                    if (status.currentHex != null) {   //rangehex
                                        status.reason = "";  //reset variables
                                        status.blocked = false;
                                        result.resetreportingonly();
                                        int firstsidetest = result.sourceExitHexspine + 1;
                                        int secondsidetest = result.sourceExitHexspine + 4;
                                        if (firstsidetest > 5) {
                                            firstsidetest -= 6;
                                        }
                                        if (secondsidetest > 5) {
                                            secondsidetest -= 6;
                                        }
                                        // find match between these sidetests and the actual hexside; if no match then skip
                                        int hexsidetouched = status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow));
                                        if (hexsidetouched == firstsidetest) {
                                            Hex testhex = getAdjacentHex(status.currentHex, firstsidetest);
                                            if (!testhex.getCenterLocation().getTerrain().isRoofless()) {
                                                status.reason = "Source or Target location is in a blind hex (A6.4)";
                                                status.blocked = true;
                                                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                                return true;
                                            }
                                        } else if (hexsidetouched == secondsidetest) {
                                            Hex testhex = getAdjacentHex(status.currentHex, secondsidetest);
                                            if (!testhex.getCenterLocation().getTerrain().isRoofless()) {
                                                status.reason = "Source or Target location is in a blind hex (A6.4)";
                                                status.blocked = true;
                                                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                                return true;
                                            }
                                        } else {
                                            return false;
                                        }
                                    }
                                }
                            } else {
                                status.reason = "Source or Target location is in a blind hex (A6.4)";
                                status.blocked = true;
                                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                return true;
                            }
                        }
                    }
                }
                // code added by DR to handle fire through a factory hex from/to another level outside the factory
                else if ((status.currentTerrain.getLOSCategory() == Terrain.LOSCategories.FACTORY) && (status.LOSLeavesBuilding || status.targetElevation> status.currentTerrainHgt + status.currentTerrain.getHeight()) &&
                        (!status.currentHex.getCenterLocation().getTerrain().isRoofless()) && (!status.currentTerrain.getName().contains("Interior Factory Wall"))) {
                    if(status.LOSis60Degree || status.LOSisHorizontal) {  //need one of the adjacent hexes to be roofless
                        if (status.rangeToTarget % 2 == 0) { // at even range, blind hex
                            status.reason = "Source or Target location is in a blind hex (B10.23)";
                            status.blocked = true;
                            result.setBlocked(status.currentCol, status.currentRow, status.reason);
                            return true;
                        } else {  // range is odd so need to check if one of the adjacent hexes is roofless, currentHex isn't or wouldn't be here
                            // so need to check if second hex is roofless
                            if (rangehex != null) {
                                status.reason = "";  //reset variables
                                status.blocked = false;
                                result.resetreportingonly();
                                int firstsidetest = result.sourceExitHexspine + 1;
                                int secondsidetest = result.sourceExitHexspine + 4;
                                if (firstsidetest > 5) {
                                    firstsidetest -= 6;
                                }
                                if (secondsidetest > 5) {
                                    secondsidetest -= 6;
                                }
                                // find match between these sidetests and the actual hexside; if no match then skip
                                int hexsidetouched=status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow));
                                if(hexsidetouched==firstsidetest){
                                    Hex testhex = getAdjacentHex(status.currentHex, firstsidetest);
                                    if (!testhex.getCenterLocation().getTerrain().isRoofless()) {
                                        status.reason = "Source or Target location is in a blind hex (A6.4)";
                                        status.blocked = true;
                                        result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                        return true;
                                    }
                                }
                                else if(hexsidetouched==secondsidetest){
                                    Hex testhex = getAdjacentHex(status.currentHex, secondsidetest);
                                    if (!testhex.getCenterLocation().getTerrain().isRoofless()) {
                                        status.reason = "Source or Target location is in a blind hex (A6.4)";
                                        status.blocked = true;
                                        result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                        return true;
                                    }
                                }
                                else {
                                    return false;
                                }
                            }

                        }
                    }
                    else {
                        if(status.rangeToTarget ==1 && status.targetHex.getCenterLocation().getTerrain().isRoofless() ){
                            return false;
                        }
                        status.reason = "Source or Target location is in a blind hex (A6.4)";
                        status.blocked = true;
                        result.setBlocked(status.currentCol, status.currentRow, status.reason);
                        return true;
                    }
                }
                // see if ground level alone creates blind hex
                else if ((isCliffHexside && !cliffalonghexsideinthishex) ||(status.groundLevel > Math.min(status.sourceElevation + sourceadj, status.targetElevation + targetadj) &&
                        status.groundLevel  < Math.max(status.sourceElevation + sourceadj, status.targetElevation + targetadj) &&
                        isBlindHex(status, 0, false, 0))){ //nearestHexsideIsCliff(status.currentCol, status.currentRow, status, result), cliffHexsideTerrainHeightadjustment))) {

                    status.reason = "Source or Target location is in a blind hex (B10.23)";
                    status.blocked = true;
                    result.setBlocked(status.currentCol, status.currentRow, status.reason);
                    return true;
                }

                // hindrance creates "blind hex", if not target/source hex
                else if (!status.currentHex.equals(status.targetHex) && !status.currentHex.equals(status.sourceHex)) {

                    // only one hindrance for out-of-season orchard
                    if ("Orchard, Out of Season".equals(status.currentTerrain.getName())) {

                        if (status.rangeToTarget == 1) {

                            if (addHindranceHex(status, result))
                                return true;
                        }
                    }
                    // code added by DR to handle LOS over roofless factory; no hindrance from higher elevation
                    else if (isCliffHexside || status.currentTerrain.getLOSCategory() == Terrain.LOSCategories.FACTORY || status.currentTerrain.getLOSCategory() == Terrain.LOSCategories.OPEN)
                        return false;
                    else {
                        // add hindrance
                        if (addHindranceHex(status, result))
                            return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Applies the LOS rules to a single point; adjusts the status if the LOS enters a new hex
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean  checkTerrainHeightRule(LOSStatus status, LOSResult result) {
        // code added by DR to deal with rooftop 1/2 level and cellars
        double sourceadj=0;
        double targetadj=0;
        double obstacleadj=0;
        int rooftopadj=0;
        Hex rangehex=null;
        if(status.source.getTerrain().isRooftop() && status.source.getLevelInHex() !=1) {  // hack to handle SK (all buildings single story
            sourceadj=-0.5;
            rooftopadj=1;
            rangehex=status.sourceHex;
        }
        if(status.target.getTerrain().isRooftop() && status.target.getLevelInHex() !=1) {  // hack to handle SK (all buildings single story) {
            targetadj=-0.5;
            rooftopadj=1;
            rangehex=status.targetHex;
        }
        if(status.source.getTerrain().getName().contains("Railroad, Embankment")) {
            sourceadj=+0.5;
        }
        if(status.target.getTerrain().getName().contains("Railroad, Embankment")) {
            targetadj=+0.5;
        }
        if(status.currentTerrain.isHalfLevelHeight() && status.currentTerrain.isBuilding() ) {
            obstacleadj=+0.5;
        }
        if(status.currentTerrain.isHalfLevelHeight() && status.currentTerrain.getName().contains("Railroad, Embankment") ) {
            obstacleadj=+0.5;
        }
        if(status.source.getTerrain().isCellar()) {
            sourceadj=+1;
        }
        if(status.target.getTerrain().isCellar()) {
            targetadj=+1;
        }
        // test for Hindrance later; this ensures that plateau effect is tested properly
        if ("Orchard, Out of Season".equals(status.currentTerrain.getName())) {
            obstacleadj = -1.0;
        }
        // code to fix groundlevel when checking LOS to/from vertex
        // Dec 23 commented out these lines as causing bd02 issues; need to see if it creates other issues; code was added to address issue #418
        //if (!(status.sourceHex.getNearestLocation(status.currentCol, status.currentRow).equals(status.sourceHex.getCenterLocation())) && !status.sourceHex.isDepressionTerrain() && status.sourceHex.equals(status.tempHex)){status.groundLevel = status.sourceHex.getBaseHeight();}
        //if (!(status.targetHex.getNearestLocation(status.currentCol, status.currentRow).equals(status.targetHex.getCenterLocation())) && !status.targetHex.isDepressionTerrain() && status.targetHex.equals(status.tempHex)){status.groundLevel = status.targetHex.getBaseHeight();}

        if ( (status.groundLevel + status.currentTerrainHgt + obstacleadj== Math.max(status.sourceElevation + sourceadj, status.targetElevation + targetadj)) &&
                (status.groundLevel + status.currentTerrainHgt+obstacleadj > Math.min(status.sourceElevation+ sourceadj, status.targetElevation + targetadj))) {

            // add a B10.2 EXC test; ignore same level terrain in lower level adj hex and vice versa
            if (status.rangeToSource==1 && (status.currentTerrainHgt+ obstacleadj==0 && status.sourceElevation> status.currentHex.getBaseLevelofHex()) &&
                    status.sourceHex.getHexCenter().distance(status.currentCol, status.currentRow)  < status.sourceHex.getHexCenter().distance(status.currentHex.getHexCenter().getX(), status.currentHex.getHexCenter().getY())) {
                return false;
            }
            if (status.rangeToTarget==1 && (status.currentTerrainHgt+ obstacleadj==0 && status.targetElevation> status.currentHex.getBaseLevelofHex()) &&
                    status.targetHex.getHexCenter().distance(status.currentCol, status.currentRow)  < status.targetHex.getHexCenter().distance(status.currentHex.getHexCenter().getX(), status.currentHex.getHexCenter().getY())) {
                return false;
            }
            // special case to ignore inhex LOSH terrain in source/target hex when los to vertex
            if(status.rangeToSource==0 || status.rangeToTarget==0){
                if(status.currentTerrain.isLowerLOSHindrance() || status.currentTerrain.isLOSHindrance()){
                    return false;} // LOSH in target/source to/from vertex does not block LOS or add LOSH
            }
            // can ignore this rule for slopes/hillocks - handled by blind hex rule
            if(status.slopes || status.startsOnHillock || status.endsOnHillock) {
                return false;
            }

            // can also ignore for bocage
            if(BOCAGE.equals(status.currentTerrain.getName())){
                return false;
            }
            // can also ignore for Rowhouse or Interior Factory walls - handled by blind hex rule
            if(status.currentTerrain.isRowhouseFactoryWallOrBreach()){
                return false;
            }

            // perform roofless test
            if (!status.LOSLeavesBuilding && (status.target.getTerrain().isFactoryTerrain() | status.source.getTerrain().isFactoryTerrain()) && !(status.currentTerrain.isOutsideFactoryWall())  ) {  //LOS is within a factory
                // no rooftop LOS if source/target are not in same hex (unless current hex is roofless or first roofed hex)
                if(!status.sourceHex.equals(status.targetHex)) {  //same-hex LOS is ok in factory
                    if(status.LOSis60Degree || status.LOSisHorizontal) {  //need one of the adjacent hexes to be roofless
                        if(status.rangeToSource % 2 ==0){ // at even range do normal hex change
                            return isRooftopLOSBlocked(status.currentHex, status.currentTerrain, status.currentTerrainHgt, status, result, rooftopadj);
                        }
                        else {  // range is odd so need one of the adjacent hexes to be roofless
                            if (!isRooftopLOSBlocked(status.currentHex, status.currentTerrain, status.currentTerrainHgt, status, result, rooftopadj)) {
                                return false;  // if first hex is roofless then LOS not blocked
                            }
                            else {  //need to check if second hex is roofless
                                if(rangehex !=null) {
                                    status.reason = "";  //reset variables
                                    status.blocked = false;
                                    result.resetreportingonly();
                                    int firstsidetest = result.sourceExitHexspine + 1;
                                    int secondsidetest = result.sourceExitHexspine + 4;
                                    if (firstsidetest > 5) {
                                        firstsidetest -= 6;
                                    }
                                    if (secondsidetest > 5) {
                                        secondsidetest -= 6;
                                    }

                                    int hexsidetouched=status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow));
                                    if(hexsidetouched==firstsidetest){
                                        Hex testhex = getAdjacentHex(status.currentHex, firstsidetest);
                                        return isRooftopLOSBlocked(testhex, testhex.getCenterLocation().getTerrain(), testhex.getCenterLocation().getTerrain().getHeight(), status, result, rooftopadj);
                                    }
                                    else if(hexsidetouched==secondsidetest){
                                        Hex testhex = getAdjacentHex(status.currentHex, secondsidetest);
                                        return isRooftopLOSBlocked(testhex, testhex.getCenterLocation().getTerrain(), testhex.getCenterLocation().getTerrain().getHeight(), status, result, rooftopadj);
                                    }
                                    else {
                                        return false;
                                    }
                                }
                                return true;
                            }
                        }
                    }
                    else {
                        return isRooftopLOSBlocked(status.currentHex, status.currentTerrain, status.currentTerrainHgt, status, result, rooftopadj);
                    }
                }
            }

            // perform cliff hexside test
            if(status.LOSis60Degree || status.LOSisHorizontal) {  //need hexside to be cliff
                if (status.rangeToSource % 2 != 0) { // at odd range check for cliff
                    int x = getHexsideWhenLOSAlongHexside(status);
                    // if cliff then check if hex with lower terrain block
                    if(x !=-1 && status.currentHex.getHexsideLocation(x).getTerrain().isCliff()) {
                        Hex temp = getAdjacentHex(status.currentHex, x);
                        int lowerHexheight;
                        // ignore any source/target hex
                        if(!temp.equals(status.sourceHex) && !temp.equals(status.targetHex)){
                            lowerHexheight= Math.min(status.currentHex.getBaseLevelofHex(), temp.getBaseLevelofHex());
                        } else {
                            lowerHexheight = status.currentHex.getBaseLevelofHex();
                        }
                        if (lowerHexheight < Math.max(status.sourceElevation, status.targetElevation)) {return false;}
                    }
                }
            }
            // are entering/exiting gully restrictions satisfied?
            if ((!(status.ignoreGroundLevelHex != null &&
                    status.ignoreGroundLevelHex.containsExtended(status.currentCol, status.currentRow) ) &&
                    !(status.entersTargetDepression && status.currentHex.isDepressionTerrain()) &&
                    // second test deals with terrain obstacles (woods) in depression hex (B19.21)
                    (!(status.exitsSourceDepression && status.currentTerrain.isDepression()) || (status.currentHex.isDepressionTerrain() && status.currentTerrainHgt >= 1) ))
                    ) {

                    // Need to handle special case where source unit is adjacent to a water obstacle looking
                    // at a target in the water obstacle. We can ignore the bit of open ground that extends into
                    // the first water hex.
                    if (!(status.currentHex.getCenterLocation().getTerrain().isWaterTerrain() &&
                            status.currentTerrain.getHeight() < 1 &&
                            ((status.rangeToSource == 1 && status.sourceElevation > status.targetElevation &&
                                    status.target.getHex().getCenterLocation().getTerrain().isWaterTerrain()) ||
                                    (status.rangeToTarget == 1 && status.targetElevation > status.sourceElevation &&
                                            status.source.getHex().getCenterLocation().getTerrain().isWaterTerrain())))) {

                        // if Tower Hindrance (Dinant Bridge ruins) then hindrance
                        if ( "Huts".equals(status.currentTerrain.getName()) ||"Tower Hindrance".equals(status.currentTerrain.getName())) {
                            if (addHindranceHex(status, result)) {
                                return true;
                            }
                        } else {
                            status.reason = "Must have a height advantage to see over this terrain (A6.2)";
                            status.blocked = true;
                            result.setBlocked(status.currentCol, status.currentRow, status.reason);
                            return true;
                        }
                    }

            }
        } else {
            if ("Orchard, Out of Season".equals(status.currentTerrain.getName()) && (status.groundLevel + status.currentTerrainHgt == Math.max(status.sourceElevation + sourceadj, status.targetElevation + targetadj)) &&
                    (status.groundLevel + status.currentTerrainHgt > Math.min(status.sourceElevation+ sourceadj, status.targetElevation + targetadj))){
                if (addHindranceHex(status, result)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Checks if terrain is higher than both the source and target
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkTerrainIsHigherRule(LOSStatus status, LOSResult result) {
        // code added by DR to deal with rooftop 1/2 level and cellars
        double sourceadj=0;
        double targetadj=0;
        double obstacleadj=0;
        // Rooftop special case
        if(status.source.getTerrain().isRooftop() && status.source.getLevelInHex() !=1) {
            sourceadj=-0.5;
        }
        if(status.target.getTerrain().isRooftop() && status.target.getLevelInHex() !=1) {
            targetadj=-0.5;
        }
        //Railroad, Embankment special case
        if(status.source.getTerrain().getName().contains("Railroad, Embankment")) {
            sourceadj=+0.5;
        }
        if(status.target.getTerrain().getName().contains("Railroad, Embankment")) {
            targetadj=+0.5;
        }
        // Hillock special case - source or target is on a hillock
        if(status.startsOnHillock){
            sourceadj =+ 0.5;
        }
        if (status.endsOnHillock) {
            targetadj =+ 0.5;
        }
        if(status.currentTerrain.isHalfLevelHeight() && !status.currentTerrain.isHexsideTerrain()) {
            obstacleadj=+0.5;
        }
        // cellar special case
        if(status.source.getTerrain().isCellar()) {
            sourceadj=+1;
        }
        if(status.target.getTerrain().isCellar()) {
            targetadj=+1;
        }

        // ignore special case for split terrain - different rule
        if(status.currentTerrain.hasSplit() &&
                status.groundLevel == status.sourceElevation + sourceadj &&
                status.groundLevel == status.targetElevation + targetadj){
            return false;
        }

        // ignore bocage, hillock and partial orchard- different rules
        if( BOCAGE.equals(status.currentTerrain.getName()) || PARTIALORCHARD.equals(status.currentTerrain.getName())
                || HILLOCK.equals(status.currentTerrain.getName())){
            return false;
        }

        if (status.groundLevel + status.currentTerrainHgt + obstacleadj > status.sourceElevation + sourceadj &&
                status.groundLevel + status.currentTerrainHgt + obstacleadj > status.targetElevation + targetadj) {
            //test for in source or target
            if ((status.targetHex.equals(status.currentHex)|| status.sourceHex.equals(status.currentHex)) &&
                    // are there any other 1 level hindrances?
                    (status.currentTerrain.getName().equals("Orchard") || status.currentTerrain.getName().equals("Palm Trees") ||
                    status.currentTerrain.getName().equals("Light Woods"))) {
                return false; //LOSH terrain in vertex hex does not block LOS from/to vertex
            } else if ((status.LOSis60Degree || status.LOSisHorizontal) && status.rangeToSource % 2 != 0){ // range is odd
                    int x = getHexsideWhenLOSAlongHexside(status);
                    if(x !=-1 ) {
                        Hex temp = getAdjacentHex(status.currentHex, x);
                        if ((status.targetHex.equals(temp)|| status.sourceHex.equals(temp)) &&
                            (status.currentTerrain.getName().equals("Orchard") || status.currentTerrain.getName().equals("Palm Trees") ||
                            status.currentTerrain.getName().equals("Light Woods"))){
                            return false;
                        }
                    }
            }
            // terrain blocks LOS
            //ToDo fix this - using an exception test here is not best way to handle
            if (sanddunetest(status)){
            //if((status.source.getTerrain().getName().contains("Sand Dune, Low") || status.source.getUpLocation().getTerrain().getName().contains("Sand Dune, Low")) &&
            //        (status.target.getTerrain().getName().contains("Sand Dune, Low") || status.target.getUpLocation().getTerrain().getName().contains("Sand Dune, Low")) &&
            //        status.currentTerrain.getName().contains("Sand Dune")) {
                return false;
            }
            if (status .currentTerrain.isLOSObstacle() && !status.currentTerrain.getName().contains("Light Woods")) {
                status.reason = "Terrain is higher than both the source and target (A6.2)";
                status.blocked = true;
                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                return true;
            }
            // must be hindrance
            else {
                // code added by DR to handle factory LOS (leaves building and within building)
                if (!status.LOSLeavesBuilding && status.currentTerrain.getLOSCategory() == Terrain.LOSCategories.FACTORY) {
                    return false;
                } else if (status.LOSLeavesBuilding && status.currentTerrain.getLOSCategory() == Terrain.LOSCategories.FACTORY) {
                    status.reason = "Terrain is higher than both the source and target (A6.2)";
                    status.blocked = true;
                    result.setBlocked(status.currentCol, status.currentRow, status.reason);
                    return true;
                    // code added by DR to handle LOS underneath a bridge
                } else if ((status.currentTerrain.isBridge() || status.currentTerrain.getName().contains("Road")) && (status.groundLevel> status.sourceElevation && status.groundLevel > status.targetElevation) ) {
                    return false;
                } else if (!status.slopes){ // added slopes test to fix issue 502 DR
                    // add hindrance
                    if (status.currentTerrain.getName().contains("Volga Pier")) {
                        return addVolgaPierHindrance(status, result);
                    } else if (addHindranceHex(status, result)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
    /** handle inherent terrain half hexes abutting another map where the other half-hex determines centerLocation terrain (board down or to the right)
     *  tests of such terrain is a "spill" from adjacent hex (true) or actually inherent (false)
     */
    private boolean inherentspilltest(LOSStatus status){
      int[] pixelshiftcol = {0, 10, 10, 0, -10, -10};
      int[] pixelshiftrow = {-10, -10, 10, 10, 10, -10};
      for (int x=0; x<6; x++){
          //if (onMap(status.currentCol + pixelshiftcol[x], status.currentRow + pixelshiftrow[x])) {
              if (status.currentHex.contains(status.currentCol + pixelshiftcol[x], status.currentRow + pixelshiftrow[x])) {
                  Terrain terraintest = getGridTerrain(status.currentCol + pixelshiftcol[x], status.currentRow + pixelshiftrow[x]);
                  if (terraintest == status.currentTerrain) {
                      return false;
                  }
              }
          //}
      }
      return true;
    }


    /**
     * Applies hillocks rules
     * Note that his rule supersedes the "check half-level terrain" rule
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkHillockRule(LOSStatus status, LOSResult result) {

        // only applicable to same elevations
        if(hillockRuleApplicable(status)){

            // both units on a hillock - always clear
            if(status.startsOnHillock && status.endsOnHillock) {
                // unless crosses a Hillock Summit
                if (status.currentTerrain.getName().equals("Hillock Summit") && (range(status.sourceHex, status.currentHex, getMapConfiguration()) != 1 && range(status.targetHex, status.currentHex, getMapConfiguration())!=1)){
                    return blockByHillock(status, result);
                }
                return false;
            }

            // one unit on a hillock
            else if(status.startsOnHillock || status.endsOnHillock) {
                // blocked if crosses hillock summit
                if (status.currentTerrain.getName().equals("Hillock Summit")){
                    return blockByHillock(status, result);
                }
                // check intervening hillocks
                if(status.startsOnHillock && status.crossedHillocks.size()
                        - (status.targetAdjacentHillock != null ? 1 : 0) // ignore hillock adjacent to target
                        + (status.exitsSlopeHexside()           ? 1 : 0) // adjust if starting on slope
                        > 2) {

                    return blockByHillock(status, result);

                } else if(status.endsOnHillock && status.crossedHillocks.size()
                        - (status.sourceAdjacentHillock != null ? 1 : 0) // ignore hillock adjacent to source
                        + (status.entersSlopeHexside()          ? 1 : 0) // adjust if ending on slope
                        > 1) {

                    return blockByHillock(status, result);
                }

                // check intervening wall/hedge
                else if (WALL.equals(status.currentTerrain.getName()) || HEDGE.equals(status.currentTerrain.getName()) ){

                    if(status.firstWallCrossed == null) {

                        status.firstWallCrossed = status.currentHex.getNearestLocation(status.currentCol, status.currentRow);
                        status.firstWallPoint = new Point(status.currentCol, status.currentRow);
                    }

                    else  {
                        // find the wall location and the location in the opposite hex
                        Location nearestLocation = status.currentHex.getNearestLocation(status.currentCol, status.currentRow);
                        Hex locationHex = nearestLocation.getHex();
                        int locationHexside = locationHex.getLocationHexside(nearestLocation);
                        Hex oppositeHex = getAdjacentHex(locationHex, locationHexside);
                        Location oppositeLocation = oppositeHex.getHexsideLocation(Hex.getOppositeHexside(locationHexside));

                        if(!nearestLocation.isCenterLocation() &&
                                (nearestLocation == status.firstWallCrossed || oppositeLocation == status.firstWallCrossed)) {

                            return false;
                        }
                        else {

                            // pretend we're not on a hillock and use check hexside rule to see if wall/hedge blocks
                            boolean startsOnHillock = status.startsOnHillock;
                            boolean endsOnHillock = status.endsOnHillock;
                            status.startsOnHillock = false;
                            status.endsOnHillock = false;
                            if (checkHexsideTerrainRule(status, new LOSResult()) && status.firstWallPoint.distance(status.currentCol, status.currentRow) > 15) {

                                status.reason = "More than one intervening wall/hedge (F6.4)";
                                status.blocked = true;
                                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                return true;
                            }
                            else {
                                status.startsOnHillock = startsOnHillock;
                                status.endsOnHillock = endsOnHillock;
                                status.blocked = false;
                                status.reason = "";
                            }
                        }
                    }
                }

                // check intervening rubble
                else if (STONE_RUBBLE.equals(status.currentTerrain.getName()) || WOODEN_RUBBLE.equals(status.currentTerrain.getName())){
                    // F6.412 can only see adjacent hex past 2nd rubble
                    if((status.currentHex != status.firstRubbleCrossed) && (range(status.currentHex, status.targetHex, getMapConfiguration()) != 1)) {

                        status.reason = "More than one intervening rubble hex (F6.4)";
                        status.blocked = true;
                        result.setBlocked(status.currentCol, status.currentRow, status.reason);
                        return true;
                    }
                }
            }

            // ignore "adjacent" hillocks if not entrenched
            else if((status.sourceAdjacentHillock != null && status.sourceAdjacentHillock.contains(status.currentHex) && !status.source.getTerrain().isEntrenchmentTerrain()) ||
                    (status.targetAdjacentHillock != null && status.targetAdjacentHillock.contains(status.currentHex) && !status.target.getTerrain().isEntrenchmentTerrain())) {
                return false;
            }

            // neither is on hillock, los passes through summit, blocked
            else if (status.currentTerrain.getName().equals("Hillock Summit")){
               return blockByHillock(status, result);
            }

            //check other 1/2 level terrain
            else if(status.currentTerrain.isHalfLevelHeight() && !status.currentTerrain.isHexsideTerrain()) {
                return applyHalfLevelTerrain(status, result);
            }
        }
        return false;
    }

    /**
     * Set status and result when LOS blocked by hillock
     * @param status the LOS status
     * @param result the LOS result
     * @return always true
     */
    private boolean blockByHillock(LOSStatus status, LOSResult result) {
        status.reason = "Intervening hillock (F6.4)";
        status.blocked = true;
        result.setBlocked(status.currentCol, status.currentRow, status.reason);
        return true;
    }

    /**
     * @param status the LOS status
     * @return true if hillock rules are applicable to the LOS status
     */
    private boolean hillockRuleApplicable(LOSStatus status) {

        return status.groundLevel + status.currentTerrainHgt == status.sourceElevation &&
                status.groundLevel + status.currentTerrainHgt == status.targetElevation &&
                (status.crossingHillock != null ||
                        status.startsOnHillock ||
                        status.endsOnHillock ||
                        status.sourceAdjacentHillock != null ||
                        status.targetAdjacentHillock != null);
    }

    /**
     * This class represents the set of hexes that make up a Hillock
     */
    private class Hillock {

        HashSet<Hex> hexes = new HashSet<Hex>(10);

        /**
         * Add a hex
         * @param hex the hex
         */
        public void addHex(Hex hex) {
            hexes.add(hex);

        }

        /**
         * @param hex the hex
         * @return true if the given hex is part of the hillock
         */
        public boolean contains(Hex hex) {
            return hexes.contains(hex);
        }
        /**
         * @return the number of hexes in the hillock
         */
        public int size() {
            return hexes.size();
        }

        /**
         * @param hex the hex
         * @return true if the given hex is not part of the hillock but adjacent to one of the hexes
         */
        @SuppressWarnings("unused")
        public boolean isAdjacent(Hex hex) {

            if(hexes.contains(hex)) {
                return false;
            }

            for(Hex h : hexes) {
                if(range(h, hex, getMapConfiguration()) == 1) {
                    return true;
                }

            }

            return false;
        }

        /**
         * @return true if any hex in given hillock is adjacent to this hillock
         */
        public boolean isAdjacent(Hillock hillock) {

            for(Hex outer : hillock.getHexes()){
                for(Hex inner : hexes){
                    if (range(inner, outer, getMapConfiguration()) == 1){
                        return true;
                    }
                }
            }
            return false;
        }

        /**
         * Copies all hexes from the given hillock into this hillock
         * @param hillock the hillock
         */
        public void merge(Hillock hillock){

            // can't merge with oneself
            if(this == hillock){
                return;
            }

            hexes.addAll(hillock.getHexes());

/* 		for(Hex h : hillock.getHexes()){
			hexes.add(h);
		}
 */
        }

        /**
         * @return the set of hexes in this hillock
         */
        public HashSet<Hex> getHexes() {
            return hexes;
        }

    }

    /**
     * @param hex the hex
     * @return the hillock containing the given hex; null if none
     */
    private Hillock getHillock(Hex hex) {

        for(Hillock h : hillocks) {
            if(h.contains(hex)) {
                return h;
            }
        }
        return null;
    }

    /**
     * Build the hillocks
     * Assumes the hexgrid is current
     */
    public void buildHillocks() {

        // remove existing hillocks
        hillocks = new HashSet<Hillock>();

        // loop changed by DR to handle unlimited cropping
        for (int x = 0; x < hexGrid.length; x++) {
            for (int y = 0; y < hexGrid[x].length; y++) { // add 1 hex if odd
                if (HILLOCK.equals(getHex(x, y).getCenterLocation().getTerrain().getName())) {

                    Hillock h = new Hillock();
                    h.addHex(getHex(x, y));
                    hillocks.add(h);
                }
            }
        }

        // consolidate hillocks into a hew hash set
        HashSet<Hillock> newHillocks = new HashSet<Hillock>();
        while (hillocks.size() > 0) {

            // cycle through hillocks repeatedly - creating one hillock each time through
            boolean consolidation = true;
            while (consolidation && hillocks.size() > 1) {

                // get the first hillock
                Iterator<Hillock> i = hillocks.iterator();
                Hillock hillock = i.next();

                // is there an adjacent hillock?
                consolidation = false;
                while (i.hasNext()) {

                    // consolidate one adjacent hillock
                    Hillock h = i.next();
                    if (hillock.isAdjacent(h)) {
                        hillock.merge(h);
                        i.remove();
                        consolidation = true;
                    }
                }
            }

            // move the created hillock
            Iterator<Hillock> i = hillocks.iterator();
            Hillock h = i.next();
            newHillocks.add(h);
            i.remove();
        }

        hillocks = newHillocks;
    }

    /**
     * Checks rules for half-level terrain
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkHalfLevelTerrainRule(LOSStatus status, LOSResult result) {

        // special rules for hillocks
        if ((hillockRuleApplicable(status) && !status.slopes) || hillockHindranceToLowerElevation(status)) {

            // apply max one hindrance for grain/brush
            if (status.firstHalfLevelHindrance == null &&
                    (BRUSH.equals(status.currentTerrain.getName()) || GRAIN.equals(status.currentTerrain.getName()) || "Rice Paddy, In Season".equals(status.currentTerrain.getName())) &&
                    !(status.startsOnHillock && status.endsOnHillock)) {

                status.firstHalfLevelHindrance = status.currentHex;
                if (addHindranceHex(status, result)) {
                    return true;
                }
            }
            return false;
        }

        // code added by DR to deal with rooftop 1/2 level
        double sourceadj=0;
        double targetadj=0;
        if(status.source.getTerrain().isRooftop() && status.source.getLevelInHex() !=1 && !(status.target.getTerrain().isRooftop())) {
            sourceadj=-0.5;
        }
        if(status.target.getTerrain().isRooftop() && status.target.getLevelInHex() !=1 && !(status.source.getTerrain().isRooftop())) {
            targetadj=-0.5;
        }
        if(status.source.getTerrain().getName().contains("Railroad, Embankment")) {
            sourceadj=+0.5;
        }
        if(status.target.getTerrain().getName().contains("Railroad, Embankment")) {
            targetadj=+0.5;
        }
        //ToDo fix this - using an exception test here is not best way to handle
        if (sanddunetest(status)){
            return false;
        }
        return status.currentTerrain.isHalfLevelHeight() &&
                !status.currentTerrain.isHexsideTerrain() &&
                status.groundLevel + status.currentTerrainHgt == status.sourceElevation+sourceadj &&
                status.groundLevel + status.currentTerrainHgt == status.targetElevation+targetadj &&
                !status.slopes && applyHalfLevelTerrain(status, result);
    }

    private boolean sanddunetest(LOSStatus status) {
        Boolean test1 = false; Boolean test2 = false;
        if(status.source.getTerrain().getName().contains("Sand Dune, Low")) {
            test1 = true;
        }
        else {
            if (status.source.getUpLocation() != null) {
                if (status.source.getUpLocation().getTerrain().getName().contains("Sand Dune, Low")) {
                    test1 = true;
                }
            }
        }
        if (status.target.getTerrain().getName().contains("Sand Dune, Low")) {
            test2 = true;
        }
        else {
            if (status.target.getUpLocation() != null) {
                if (status.target.getUpLocation().getTerrain().getName().contains("Sand Dune, Low")) {
                    test2 = true;
                }
            }
        }
        if (test1 && test2 & status.currentTerrain.getName().contains("Sand Dune")) {
            return true;
        }
        return false;
    }

    /**
     * Logic for when to apply grain/brush hindrance from hillock to lower elevation
     * @param status the LOS status
     * @return true in hindrance applicable
     */
    private boolean hillockHindranceToLowerElevation(LOSStatus status) {
        return (status.startsOnHillock &&
                status.groundLevel + status.currentTerrainHgt == status.sourceElevation &&
                status.groundLevel + status.currentTerrainHgt >  status.targetElevation)
                ||
                (status.endsOnHillock &&
                        status.groundLevel + status.currentTerrainHgt == status.targetElevation &&
                        status.groundLevel + status.currentTerrainHgt >  status.sourceElevation);
    }

    public void setDeirLip() {
        // step through each hex and reset the terrain.
        for (int col = 0; col < getHexGrid().length; col++) {
            for (int row = 0; row < getHexGrid()[col].length; row++) {
                if(getHexGrid()[col][row].getCenterLocation().getTerrain().getName().equals("Deir")) {
                    // start with a dier hex
                    for (int a = 0; a < 6; a++) {
                        Hex testhex = getAdjacentHex(getHexGrid()[col][row], a);
                        if ((testhex == null) || !(testhex.getCenterLocation().getTerrain().getName().equals("Deir"))) {
                            // if adjacent hex is NOT a dier then the hexside must be a dier lip
                            getHexGrid()[col][row].setHexsideTerrain(a, getTerrain("Deir Lip"));
                            getHexGrid()[col][row].setHexsideLocationTerrain(a, getTerrain("Deir Lip"));
                        }
                    }
                }
            }
        }

        /*//ToDo rework this as string test will no longer work - using different values
        if (losonoverlays.newlosdata.getMapConfiguration().equals("ToplefthalfheightEqualRowCount") || losonoverlays.newlosdata.getA1CenterY() == 65) {
            for (losonoverlays.currentx = 0; losonoverlays.currentx < losonoverlays.newlosdata.getWidth(); losonoverlays.currentx++) {
                for (losonoverlays.currenty = 0; losonoverlays.currenty < losonoverlays.newlosdata.getHeight(); losonoverlays.currenty++) { // no extra hex for boards where each col has same number of rows (eg RO)
                    if (losonoverlays.newlosdata.getHex(losonoverlays.currentx, losonoverlays.currenty).getCenterLocation().getTerrain().getName().equals("Deir")) {
                        for (int a = 0; a < 6; a++) {
                            Hex testhex = losonoverlays.newlosdata.getAdjacentHex(losonoverlays.newlosdata.getHex(losonoverlays.currentx, losonoverlays.currenty), a);
                            if ((testhex == null) || !(testhex.getCenterLocation().getTerrain().getName().equals("Deir"))) {
                                losonoverlays.newlosdata.getHex(losonoverlays.currentx, losonoverlays.currenty).setHexsideTerrain(a, losonoverlays.newlosdata.getTerrain("Deir Lip"));
                                losonoverlays.newlosdata.getHex(losonoverlays.currentx, losonoverlays.currenty).setHexsideLocationTerrain(a, losonoverlays.newlosdata.getTerrain("Deir Lip"));
                            }
                        }
                    }
                }
            }
        } else {
            for (losonoverlays.currentx = 0; losonoverlays.currentx < losonoverlays.newlosdata.getWidth(); losonoverlays.currentx++) {
                for (losonoverlays.currenty = 0; losonoverlays.currenty < losonoverlays.newlosdata.getHeight() + (losonoverlays.currentx % 2); losonoverlays.currenty++) { // add 1 hex if odd
                    if (losonoverlays.newlosdata.getHex(losonoverlays.currentx, losonoverlays.currenty).getCenterLocation().getTerrain().getName().equals("Deir")) {
                        for (int a = 0; a < 6; a++) {
                            Hex testhex = losonoverlays.newlosdata.getAdjacentHex(losonoverlays.newlosdata.getHex(losonoverlays.currentx, losonoverlays.currenty), a);
                            if ((testhex == null) || !(testhex.getCenterLocation().getTerrain().getName().equals("Deir"))) {
                                losonoverlays.newlosdata.getHex(losonoverlays.currentx, losonoverlays.currenty).setHexsideTerrain(a, losonoverlays.newlosdata.getTerrain("Deir Lip"));
                                losonoverlays.newlosdata.getHex(losonoverlays.currentx, losonoverlays.currenty).setHexsideLocationTerrain(a, losonoverlays.newlosdata.getTerrain("Deir Lip"));
                            }
                        }
                    }
                }
            }
        }*/
    }

    /**
     * Set status and result for LOS impacted by 1/2-level terrain
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    private boolean applyHalfLevelTerrain(LOSStatus status, LOSResult result) {

        if (status.currentTerrain.isLOSObstacle()) {

            status.reason = "Half level terrain is higher than both the source and/or the target (A6.2)";
            status.blocked = true;
            result.setBlocked(status.currentCol, status.currentRow, status.reason);
            return true;
        }
        else {

            // must be hindrance
            if (status.currentTerrain.getName().contains("Volga Pier")) {
                return addVolgaPierHindrance(status, result);
            } else if (addHindranceHex(status, result)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Applies the LOS rules for terrain having two terrain types (e.g. orchard)
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkSplitTerrainRule(LOSStatus status, LOSResult result) {
        double sourceadj=0;
        double targetadj=0;

        if(status.source.getTerrain().isCellar()) {
            sourceadj=+1;
        }
        if(status.target.getTerrain().isCellar()) {
            targetadj=+1;
        }
        if (status.currentTerrain.hasSplit() &&
                status.groundLevel == status.sourceElevation + sourceadj &&
                status.groundLevel == status.targetElevation + targetadj) {

            // special case for slopes
            if(status.slopes) {

                if (status.currentTerrain.isLOSObstacle()) {

                    status.reason = "This terrain blocks LOS to up-slope location";
                    status.blocked = true;
                    result.setBlocked(status.currentCol, status.currentRow, status.reason);
                    return true;
                }

                // must be hindrance
                if (addHindranceHex(status, result))
                    return true;
            }
            else if ((status.currentTerrain.isLowerLOSObstacle()) | (!status.LOSLeavesBuilding && status.currentTerrain.isOutsideFactoryWall())) {  //getLOSCategory() == Terrain.LOSCategories.FACTORY)) {

                status.reason = "This terrain blocks LOS to same same elevation Source and Target";
                status.blocked = true;
                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                return true;
            }
            else if (status.currentTerrain.isLowerLOSHindrance()) {

                // add hindrance
                if (addHindranceHex(status, result))
                    return true;
            }
        }
        return false;
    }

    /**
     * Checks if ground level is higher than source and target
     * @param status the LOS status
     * @param result the LOS result
     * @return true if the LOS is blocked
     */
    protected boolean checkGroundLevelRule(LOSStatus status, LOSResult result) {
        // code added by DR to deal with cellars and LOS underneath bridges
        double sourceadj=0;
        double targetadj=0;
        if(status.source.getTerrain().isCellar()) {
            sourceadj=+1;
        }
        if(status.target.getTerrain().isCellar()) {
            targetadj=+1;
        }
        if(status.source.getTerrain().isRooftop() && status.source.getLevelInHex() !=1) {
            sourceadj=-0.5;
        }
        if(status.target.getTerrain().isRooftop() && status.target.getLevelInHex() !=1) {
            targetadj=-0.5;
        }
        if(status.source.getTerrain().getName().contains("Railroad, Embankment")) {
            sourceadj=+0.5;
        }
        if(status.target.getTerrain().getName().contains("Railroad, Embankment")) {
            targetadj=+0.5;
        }
        if (status.currentTerrain.isBridge()) {
            status.ignoreGroundLevelHex = status.currentHex;
        }
        // perform cliff hexside test
        if(status.LOSis60Degree || status.LOSisHorizontal) {  //need hexside to be cliff
            if (status.rangeToSource % 2 != 0) { // at odd range check for cliff
                int x = getHexsideWhenLOSAlongHexside(status);
                // if cliff then check if hex with lower terrain blocks LOS
                if(x !=-1 && status.currentHex.getHexsideLocation(x).getTerrain().isCliff()) {
                    Hex temp = getAdjacentHex(status.currentHex, x);
                    int lowerHexheight;
                    // ignore any source/target hex
                    if(!temp.equals(status.sourceHex) && !temp.equals(status.targetHex)){
                        lowerHexheight= Math.min(status.currentHex.getBaseLevelofHex(), temp.getBaseLevelofHex());
                    } else {
                        lowerHexheight = status.currentHex.getBaseLevelofHex();
                    }
                    if (lowerHexheight <= Math.max(status.sourceElevation, status.targetElevation)) {return false;}
                }
            }
        }

        // Deir special case
        if (status.source.getTerrain().isEntrenchmentTerrain()  && status.sourceHex.getCenterLocation().getTerrain().getName().equals("Deir") &&
                (status.sourceElevation== status.targetElevation)){
            boolean nonlip = true;
            for (int x =0; x < 6; x++) {
                if (status.sourceHex.getHexsideLocation(x).getTerrain().getName().equals("Deir Lip")) {
                    nonlip = false;
                    break;
                }
            }
            if (nonlip) {
                status.blocked = true;
                status.reason = "Unit in entrenchment cannot see/be seen over Deir Lip (F4.4)";
                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                return true;
            }
        }
        else if (status.target.getTerrain().isEntrenchmentTerrain() && status.targetHex.getCenterLocation().getTerrain().getName().equals("Deir") &&
                (status.sourceElevation == status.targetElevation)){
            boolean nonlip = true;
            for (int x =0; x < 6; x++) {
                if (status.targetHex.getHexsideLocation(x).getTerrain().getName().equals("Deir Lip")) {
                    nonlip = false;
                    break;
                }
            }
            if (nonlip) {
                status.blocked = true;
                status.reason = "Unit in entrenchment cannot see/be seen over Deir Lip (F4.4)";
                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                return true;
            }
        }

        if (status.groundLevel > status.sourceElevation + sourceadj && status.groundLevel > status.targetElevation+ targetadj && (status.ignoreGroundLevelHex !=status.currentHex)) {

            status.reason = "Ground level is higher than both the source and target (A6.2)";
            status.blocked = true;
            result.setBlocked(status.currentCol, status.currentRow, status.reason);
            return true;
        }
        return false;
    }

    /**
     * Check if a bridge creates a hindrance
     *
     * @param status the LOS status
     * @param result the LOS result
     * @return true if LOS is blocked
     */
    protected boolean checkBridgeHindranceRule(LOSStatus status, LOSResult result) {
        if (status.currentHex.hasBridge()) {

            if (status.sourceElevation == status.targetElevation && status.sourceElevation == status.bridge.getRoadLevel()) {
                // handle special case of EmRR bridge on FB map
                for (int x = 0; x < 6; x++ ) {
                    Terrain hexsideterrain = status.currentHex.getHexsideLocation(x).getTerrain();
                    if  (hexsideterrain != null && !hexsideterrain.isDepression() && hexsideterrain.getName().contains("Railroad, Embankment")) {
                        return false; // Bridge will be half-level higher
                    }
                }
                // on bridge but not on road?
                if (status.bridgeArea.contains((double)status.currentCol, (double)status.currentRow) && !status.bridgeRoadArea.contains((double)status.currentCol, (double)status.currentRow)
                && (!status.currentTerrain.isRoad())) {

                    // add hindrance
                    if (addHindranceHex(status, result))
                        return true;
                }
            }
        }
        return false;
    }

    /**
     * Determines if a location is on one of the hexsides for a hex.
     * @param  h the hex
     * @param  l the hexside location
     */
    public boolean isAdjacentHexside(Hex h, Location l) {

        // ignore center locations
        if (l.isCenterLocation()) {

            return false;
        }
        // same hex?
        if (l.getHex().equals(h)) {

            return true;
        }

        // opposite hexside?
        for (int x = 0; x < 6; x++) {

            // get the adjacent hex for this hexside
            Hex h2 = getAdjacentHex(h, x);
            if (h2 != null) {

                // adjacent to this hexside?
                if (h2.getHexsideLocation(Hex.getOppositeHexside(x)).equals(l)) {

                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Determines if a location is one of the hexspines for a hex.
     * @param  h the hex
     * @param  l the hexside location
     */
    public boolean isHexspine(Hex h, Location l) {

        // check each hexspine
        for (int x = 0; x < 6; x++) {

            // get the adjacent hex for this hexside
            Hex h2 = getAdjacentHex(h, x);
            if (h2 != null) {

                // hexspine location?
                if (x == 0 && (h2.getHexsideLocation(2).equals(l) || h2.getHexsideLocation(4).equals(l))) return true;
                if (x == 1 && (h2.getHexsideLocation(3).equals(l) || h2.getHexsideLocation(5).equals(l))) return true;
                if (x == 2 && (h2.getHexsideLocation(4).equals(l) || h2.getHexsideLocation(0).equals(l))) return true;
                if (x == 3 && (h2.getHexsideLocation(5).equals(l) || h2.getHexsideLocation(1).equals(l))) return true;
                if (x == 4 && (h2.getHexsideLocation(0).equals(l) || h2.getHexsideLocation(2).equals(l))) return true;
                if (x == 5 && (h2.getHexsideLocation(1).equals(l) || h2.getHexsideLocation(3).equals(l))) return true;
            }
        }

        return false;
    }

    /**
     * Determines if a hexside terrain can be ignored for a hex.
     * @param  h the hex. LOS assumed to start or end in this hex
     * @param  l the hexside location
     * @param  LOSHexspine hexspine the LOS enters/leaves hex h. -1 if LOS not on hexspine.
     */
    public boolean isIgnorableHexsideTerrain(Hex h, Location l, int LOSHexspine, LOSStatus status) {

        // some useful variables
        Hex locationHex = l.getHex();
        int locationHexside = locationHex.getLocationHexside(l);
        if (locationHexside ==-1) {return true;} // ignore if location is not a hexside
        Terrain locationHexsideTerrain = locationHex.getHexsideTerrain(locationHexside);

        // ToDo confirm that this has no unforeseen impacts
        if (locationHexsideTerrain == null) { // no hexside terrain in base hex and no counter
            if(!(status.currentTerrain.isHexsideTerrain())) {
                return true;
            }
        }
        else if (status.currentTerrain.isHexsideTerrain() && locationHexsideTerrain !=  status.currentTerrain) {  // hexside terrain and counter hexside terrain don't match
            return true;
        }
        // if using hexside counter terrain, override hex/location terrain
        if (status.vaslGameInterface != null && status.vaslGameInterface.getHexside(status.currentHex) !=null){
            CounterMetadata counter = status.vaslGameInterface.getHexside((status.currentHex));
            if (counter.getTerrain().equals(status.currentTerrain.getName())){
                // always ignore if adjacent
                if (isAdjacentHexside(h, l)){
                    return true;
                } else {
                    return false;
                }
            } else if (locationHexside == counter.getCoverArch()) {
                locationHexsideTerrain= getTerrain(counter.getTerrain());
                // always ignore if adjacent
                if (isAdjacentHexside(h, l)){
                    return true;
                } else {
                    return false;
                }
            } else {
                if (status.LOSis60Degree || status.LOSisHorizontal){
                    if (status.sourceExitHexsides[0] == counter.getCoverArch() ||
                            status.sourceExitHexsides[1] == counter.getCoverArch() ||
                            status.targetEnterHexsides[0] == counter.getCoverArch()||
                            status.targetEnterHexsides[1] == counter.getCoverArch()) {
                        // always ignore if adjacent/same hex
                        if (getAdjacentHex(status.currentHex, counter.getCoverArch()).equals(status.sourceHex) ||
                                getAdjacentHex(status.currentHex, counter.getCoverArch()).equals(status.targetHex) ||
                                status.currentHex.equals(status.sourceHex) ||
                                status.currentHex.equals(status.targetHex))  {
                            return true;
                        } else {
                            return false;
                        }
                    }
                }
            }
        }

        // too far away?
        if (range(h, locationHex, getMapConfiguration()) > 2) {

            return false;
        }
        // always ignore if in source or target hex
        if (status.currentHex.equals(status.targetHex) || status.currentHex.equals(status.sourceHex)){
            return true;
        }

        // always ignore if adjacent
        if (isAdjacentHexside(h, l) && (locationHexsideTerrain != null && !(PARTIALORCHARD.equals(locationHexsideTerrain.getName()))) ) {

            return true;
        }
        // ignore hexspines if not bocage and partialorchards
        if (isHexspine(h, l) && (locationHexsideTerrain != null)) {
            if (BOCAGE.equals(locationHexsideTerrain.getName()) || PARTIALORCHARD.equals(locationHexsideTerrain.getName())) {
                return false;
            } else {
                return true;
            }
        }

        // ignore hexside terrain in adjacent hex that spills into adjacent location
        if (range(h, locationHex, getMapConfiguration()) == 1 && !l.getTerrain().isHexsideTerrain()){
            return true;
        }
        // ToDo confirm that this hack works and has no impact on other los
        // hack to handle stray pixels left behind when adding overlays

        // for LOS along a hexspine, check hexside terrain at the far end of the hexspine
        if (LOSHexspine >= 0) {

            // for locations that are 2 hexes away, let's use the corresponding
            // location in the adjacent hex
            if (range(h, locationHex, getMapConfiguration()) == 2) {

                // find the hex across the location hexside
                Hex oppositeHex = getAdjacentHex(locationHex, locationHexside);
                int oppositeHexside = locationHex.getOppositeHexside(locationHexside);
                if (oppositeHex == null) {
                    return true;
                }
                if (range(h, oppositeHex, getMapConfiguration()) > 1) {
                    // need to see if opposite source/target allows us to ignore
                    Hex otherEndHex = (h.equals(status.sourceHex) ? status.targetHex : status.sourceHex);
                    if (oppositeHex.getHexsideTerrain(oppositeHexside) != null && range(locationHex, otherEndHex, getMapConfiguration()) == 2) {
                        // need to add test for 3rd hexside which then means cannot be ignored
                        Hex thirdHex = getAdjacentHex(locationHex, LOSHexspine);
                        oppositeHexside = locationHex.getOppositeHexside(LOSHexspine);
                        if (thirdHex == null) {
                            return true;
                        }
                        if (thirdHex.getHexsideTerrain(oppositeHexside) != null && range(locationHex, otherEndHex, getMapConfiguration()) == 2) {
                            return false;
                        }
                        else {
                            return true;
                        }
                    } else {
                        return false;
                    }
                }

                // change the location values
                locationHex = oppositeHex;
                locationHexside = Hex.getOppositeHexside(locationHexside);
                l = locationHex.getHexsideLocation(locationHexside);
            }


            // The following code check the hex/hexsides listing in this table:
            //
            //	LOS Hexside Hexspine Hexside 1  Hexside 2
            //	----------- -------- ---------  ---------
            //	0           0, 4     5, 0       0, 5
            //	1           1, 5     0, 1       1, 0
            //	2           2, 0     1, 2       2, 1
            //	3           3, 1     2, 3       3, 2
            //	4           4, 2     3, 4       4, 3
            //	5           5, 3     4, 5       5, 4
            //
            //	where x is the adjacent hex, y is the hexside

            int hexside = LOSHexspine == 0 ? 5 : LOSHexspine - 1;
            int hexspine = LOSHexspine < 2 ? LOSHexspine + 4 : LOSHexspine - 2;

            Hex hex1 = getAdjacentHex(h, hexside);
            Hex hex2 = getAdjacentHex(h, LOSHexspine);

            if(hex1 == null || hex2 == null) return false;

            Location l2 = hex1.getHexsideLocation(LOSHexspine);
            Location l3 = hex2.getHexsideLocation(hexside);

            Terrain t1 = hex2.getHexsideTerrain(hexspine);
            Terrain t2 = hex1.getHexsideTerrain(LOSHexspine);
            Terrain t3 = hex2.getHexsideTerrain(hexside);

            if (t1 != null && (l.equals(l2) || l.equals(l3)) && (t2 == null || t3 == null)) {
                return true;
            }
            else {
                return false;
            }
        }
        return false;
    }

    /**
     * @param x x coordinate
     * @param y y coordinate
     * @return true if the nearest hexside is a cliff
     */
    protected boolean  nearestHexsideIsCliff(int x, int y, LOSStatus status, LOSResult result) {

        if (!(result.isLOSis60Degree()) &&  !(result.isLOSisHorizontal()) ) {
            Hex hex = gridToHex(x, y);
            Location l = gridToHex(x, y).getNearestLocation(x, y);

            return !l.isCenterLocation() && hex.hasCliff(hex.getLocationHexside(l));
        }
        else {
            // special case of LOS along hexside; need to check for depression cliff hexsides in source/target hex - code above does not work all the time
            if (status.sourceHex.isDepressionTerrain()) {
                int firsthexside = result.getSourceExitHexspine();
                int secondhexside = firsthexside + 1;
                if (secondhexside >= 6) {
                    secondhexside = secondhexside - 6;
                }

                // need to check now for cliffs connected to LOS hexside; if cliff these will need to be tested for blind hexes
                if (status.sourceHex.hasCliff(firsthexside) && status.sourceHex.hasCliff(secondhexside)) {
                    return true;
                }
            }
            if (status.targetHex.isDepressionTerrain()) {
                int firsthexside = result.getTargetEnterHexspine();
                int secondhexside = firsthexside + 1;
                if (secondhexside >= 6) {
                    secondhexside = secondhexside - 6;
                }

                // need to check now for cliffs connected to LOS hexside; if cliff these will need to be tested for blind hexes
                if (status.targetHex.hasCliff(firsthexside) && status.targetHex.hasCliff(secondhexside)) {
                    return true;
                }
            }
            return false;
        }

    }

    /**
     * Add a hindrance hex to the result
     * @param status the LOS status
     * @param result the LOS result
     * @return true if LOS is blocked
     */
    protected boolean addHindranceHex(LOSStatus status,LOSResult result) {

        // add hex if necessary
        if (!status.currentHex.equals(status.sourceHex) && !status.currentHex.equals(status.targetHex)) {

            // hindrance must be between the source and target
            if(range(status.sourceHex, status.currentHex, getMapConfiguration()) < range(status.sourceHex, status.targetHex, getMapConfiguration()) &&
               range(status.targetHex, status.currentHex, getMapConfiguration()) < range(status.sourceHex, status.targetHex, getMapConfiguration())){
                double hindrancevalue =1;
                // handle special cases where terrain hindrance is not 1
                // if LOS along hexspine, check for higher hindrance
                if((status.LOSis60Degree || status.LOSisHorizontal) && (status.rangeToSource % 2 != 0)) { // only need to check both hexes when range from source is odd

                    // roofless factory debris
                    if (status.currentTerrain.isRoofless()) {hindrancevalue = 2;
                    }
                    int firstsidetest = result.sourceExitHexspine + 1;
                    int secondsidetest = result.sourceExitHexspine + 4;
                    if (firstsidetest > 5) {
                        firstsidetest -= 6;
                    }
                    if (secondsidetest > 5) {
                        secondsidetest -= 6;
                    }
                    // find match between these sidetests and the actual hexside; if no match then skip
                    int hexsidetouched=status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow));
                    if(hexsidetouched==firstsidetest){
                        Hex testhex = getAdjacentHex(status.currentHex, firstsidetest);
                        if (testhex != null) {
                            if (testhex.getCenterLocation().getTerrain().isRoofless() || status.currentTerrain.getName().contains("Light Woods")) {
                                hindrancevalue = 2;
                            }
                            else if (status.currentTerrain.getName().contains("Rice Paddy, In Season") || status.currentTerrain.getName().contains("Rice Paddy Bank") ||
                                    status.currentTerrain.getName().contains("Light Grain")) {
                                hindrancevalue = 0.5;
                            }
                        }
                    }
                    else if(hexsidetouched==secondsidetest){
                        Hex testhex = getAdjacentHex(status.currentHex, secondsidetest);
                        if (testhex != null) {
                            if (testhex.getCenterLocation().getTerrain().isRoofless() || status.currentTerrain.getName().contains("Light Woods")) {
                                hindrancevalue = 2;
                            }
                            else if (status.currentTerrain.getName().contains("Rice Paddy, In Season") || status.currentTerrain.getName().contains("Rice Paddy Bank") ||
                                    status.currentTerrain.getName().contains("Light Grain")) {
                                hindrancevalue = 0.5;
                            }
                        }
                    } else {
                        // handles situations where pixel is part of wrong hexside
                        return false;
                    }

                }
                else if(status.currentTerrain.getName().contains("Light Woods")){
                    hindrancevalue = 2;
                }
                else if (status.currentTerrain.getName().contains("Rice Paddy, In Season") || status.currentTerrain.getName().contains("Rice Paddy Bank") ||
                        status.currentTerrain.getName().contains("Light Grain")) {
                    hindrancevalue = 0.5;
                }
                else {
                    // roofless factory debris
                    if (status.currentTerrain.isRoofless()) {hindrancevalue = 2;}
                }

                result.addMapHindrance(status.currentHex, hindrancevalue, status.currentCol, status.currentRow);

                // see if hindrance caused LOS to be blocked
                return result.isBlocked();
            }
        }
        return false;
    }

    /**
     * @param status the LOS status
     * @param terrainHeight the terrain height
     * @return true if target is in a blind hex
     */
    protected static boolean isBlindHex(LOSStatus status, int terrainHeight) {
        //  false and -99 are default values when no cliff present or no ajustment required; adjustment reflects lower terrain when LOS along cliff hexside
        return isBlindHex(status, terrainHeight, false, -99);
    }

    /**
     * @param status the LOS status
     * @param terrainHeight the terrain height
     * @param isCliffHexside is a cliff hexside?
     * @param cliffHexsideTerrainHeightadjustment lower lever of cliff when los along cliff hexside
     * @return true if target is in a blind hex
     */
    protected static boolean isBlindHex(LOSStatus status, int terrainHeight, boolean isCliffHexside, int cliffHexsideTerrainHeightadjustment) {
        // there is a formula for determining if a hex is a BlindHex
        // this method sets the variouables for the formula and also handles exceptions

        double sourceadj=0;
        double targetadj=0;
        boolean sourceortargetishalfheight=false;

        // handle LOS to/from rooftops
        if(status.source.getTerrain().isRooftop() && status.source.getLevelInHex() !=1) {
            sourceadj=-0.5;  // could be 0.5 but would that cause other problems?
            sourceortargetishalfheight=true;
        }
        if(status.target.getTerrain().isRooftop() && status.target.getLevelInHex() !=1) {
            targetadj=-0.5;   // could be 0.5 but would that cause other problems? yes with obstacle height.
            sourceortargetishalfheight=true;
        }

        double terrainHeightadj=0;
        if(sourceortargetishalfheight==true &&status.currentTerrain.isBuilding() && status.currentTerrain.isHalfLevelHeight()) { terrainHeightadj =0.5;}
        double sourceElevation = status.sourceElevation;
        double targetElevation = status.targetElevation;
        double rangeToSource = status.rangeToSource;
        double rangeToTarget = status.rangeToTarget;
        int groundLevel = status.groundLevel;
        Hex starthex=status.sourceHex;
        Hex finishhex=status.targetHex;

        // blind hex NA for same-level LOS
        if(sourceElevation == targetElevation){
            return false;
        }

        // now do rooftop adjustment - not before or will mess up previous test
        sourceElevation=sourceElevation + sourceadj;
        targetElevation=targetElevation + targetadj;

        // if LOS rising, swap source/target and use the same logic as LOS falling
        boolean swapLOS=false;
        if (sourceElevation < targetElevation) {
            // swap elevations
            swapLOS=true;
            double temp = sourceElevation;
            sourceElevation = targetElevation;
            targetElevation = temp;
            starthex=status.targetHex;
            finishhex=status.sourceHex;
            // swap range
            double rangetemp = rangeToSource;
            rangeToSource = rangeToTarget;
            rangeToTarget = rangetemp;
        }
        // now round down source elevation to full level ONLY if height above obstacle > 1 A6.42
        if (sourceElevation - (groundLevel + terrainHeight) > 1) {
            sourceElevation = Math.floor(sourceElevation);
        }
        // increment source elevation for slopes/hillocks in special case where terrain is same height as upper location
        if(status.slopes || status.startsOnHillock) {
            if (status.groundLevel + status.currentTerrainHgt == Math.max(status.sourceElevation, status.targetElevation)) {
                sourceElevation++;
            }
        }
        // los crossing cliff hexside not along hexside
        if(isCliffHexside &&!status.LOSis60Degree && !status.LOSisHorizontal) {
            Location testlocation = status.currentHex.getNearestLocation(status.currentCol, status.currentRow);
            int testhexside =status.currentHex.getLocationHexside(testlocation);
            // hack to fix LOS bug due to cliff artwork, problem mainly found on bdRB but could be elsewhere; github issue 1805
            if (status.currentHex.isDepressionTerrain() && !status.currentHex.equals(status.targetHex)) {
                return false;
            }

            // these tests are required to negate cliff in hex adjacent to source/target that would already have been tested (near to source, far from target)
            if (rangeToSource==1 && sourceElevation > terrainHeight && testlocation.getTerrain().isCliff() && starthex.getHexCenter().distance(status.currentCol, status.currentRow) < starthex.getHexCenter().distance(status.currentHex.getHexCenter().getX(), status.currentHex.getHexCenter().getY())) { //starthex.getHexsideLocation(newhexside).getTerrain().isCliff()) {
                return false;
            }
            if (rangeToTarget==1 && sourceElevation > terrainHeight && testlocation.getTerrain().isCliff() && finishhex.getHexCenter().distance(status.currentCol, status.currentRow) > finishhex.getHexCenter().distance(status.currentHex.getHexCenter().getX(), status.currentHex.getHexCenter().getY())) {
                return false;
            }
            // final test; if either source and elevation are above cliff and the other is equal to or above, then no blind hex possible
            //revised code to try and solve cliff bug Mar 26 - it may cause issues
            if ((sourceElevation >= status.currentHex.getBaseLevelofHex() && targetElevation > status.currentHex.getBaseLevelofHex()) ||
                (sourceElevation > status.currentHex.getBaseLevelofHex() && targetElevation >= status.currentHex.getBaseLevelofHex())) {
                return false;
            }
            // set ground level to top of cliff
            if (status.currentHex.getBaseLevelofHex() > status.groundLevel){
                groundLevel = status.currentHex.getBaseLevelofHex();
            }
        } else if(isCliffHexside && (status.LOSis60Degree || status.LOSisHorizontal)) {
            // -99 is default value when no ajustment required; adjustment reflects lower terrain when LOS along cliff hexside
            if (cliffHexsideTerrainHeightadjustment !=-99) {groundLevel=cliffHexsideTerrainHeightadjustment;}
        }

        //Handle EXC
        // IFW
        if(status.currentTerrain.isRowhouseFactoryWallOrBreach()) {
            // hex containing IFW hexside is "first" blind hex; use range adjustment to handle
            if(status.LOSisHorizontal || status.LOSis60Degree){
                if (swapLOS) {
                    rangeToTarget += 1;
                    rangeToSource -= 1;

                } else {
                    rangeToTarget += 1;
                    rangeToSource -= 1;
                }
            }
            else {
                rangeToTarget += 1;
                rangeToSource -= 1;
            }
        }

        // EXC: non-cliff crest line
        if (terrainHeight == 0 && (!isCliffHexside) || (isCliffHexside && status.currentHex.equals(status.sourceHex) )) {
            int depressionadj=0;
            HashSet<Integer> sidecrossed= status.getHexsideCrossed(status.currentHex);
            Iterator<Integer> i = sidecrossed.iterator();
            if(i.hasNext()) {
                int testforDepressionhexside = i.next();
                if (status.currentHex.getHexsideLocation(testforDepressionhexside).isDepressionTerrain()) {
                    depressionadj=-1;
                }
            }
            if( rangeToTarget <= Math.max(2 * (groundLevel + depressionadj + terrainHeight + terrainHeightadj) + (rangeToSource / 5) - sourceElevation - targetElevation, 0)) {
                return true;
            }
            else {
                return false;
            }
        }
        else {
            // EXC: Cliff and Bocage - # of Blind hexes
            int cliffadj = (isCliffHexside ) ? -1 : 0;
            int bocageadj = (status.currentTerrain.getName().contains("Bocage") && (sourceElevation - (groundLevel + terrainHeight) >=2 ))  ? -1 : 0;
            return getBlind(groundLevel, terrainHeight, terrainHeightadj, rangeToSource, rangeToTarget, sourceElevation, targetElevation, cliffadj, bocageadj);
        }
    }

    protected static boolean getBlind(int groundLevel, int terrainHeight, double terrainHeightadj, double rangeToSource,
        double rangeToTarget, double sourceElevation, double targetElevation, int cliffadj, int bocageadj){
        // cliffadj& bocageadj handle special case for minimum # of blind hex for cliff/bocage hexside
        return rangeToTarget <= Math.max(2 * (groundLevel + terrainHeight+ terrainHeightadj) + (rangeToSource / 5) - sourceElevation - targetElevation + 1 + cliffadj, 1 + bocageadj);
    }

    /**
     * Sets the terrain name map and populate the terrain list
     */
    public final void setTerrain(HashMap<String, Terrain> nameMap) {

        terrainNameMap = nameMap;
        for(String name : nameMap.keySet()) {

            terrainList[nameMap.get(name).getType()] = nameMap.get(name);
        }
    }

    /**
     * Determines if a point is within the map image.
     * @param c the x coordinate
     * @param r the y coordinate
     * @return true if the point is on the map
     */
    public boolean onMap(int c, int r) {

        return !(r < 0 || c < 0 || c >= gridWidth || r >= gridHeight);
    }

    /**
     * Rotates the map 180 degrees.
     */
    public void flipTerrainAndElevationGrids(VASLBoard board) {

        // flip the terrain and elevation grids - this is done after overlay terrain adjustment

        // get board limits
        int boardposx = (int) (board.bounds().getX() - board.getMap().getEdgeBuffer().getWidth());
        int boardposy = (int) (board.bounds().getY() - board.getMap().getEdgeBuffer().getHeight());
        int boardwidth = (int) board.bounds().getWidth();
        int boardheight = (int) board.bounds().getHeight();
        char[][] newterrainGrid;
        byte[][] newelevationGrid;
        newterrainGrid = new char[gridWidth][gridHeight];
        newelevationGrid = new byte[gridWidth][gridHeight];
        for (int x = 0; x < gridWidth; x++) {
            for (int y = 0; y < gridHeight; y++) {
                if (x >= boardposx && x < boardposx + boardwidth && y >= boardposy && y < boardposy + boardheight) {
                    newterrainGrid[x][y] = terrainGrid[boardwidth + boardposx - (x - boardposx) - 1][boardheight + boardposy - (y - boardposy) - 1];
                    newelevationGrid[x][y] = elevationGrid[boardwidth + boardposx - (x - boardposx) - 1][boardheight + boardposy - (y - boardposy) - 1];
                    char griditem = terrainGrid[boardwidth + boardposx - (x - boardposx) - 1][boardheight + boardposy - (y - boardposy) - 1];
                }
                else {
                    newterrainGrid[x][y] = terrainGrid[x][y];
                    newelevationGrid[x][y] = elevationGrid[x][y];
                }
            }
        }

        terrainGrid=newterrainGrid;
        elevationGrid=newelevationGrid;

        /*// to increase flipping and cropping flexibility, create a new hex grid then flip it
        Hex newhexGrid [][];
        newhexGrid =recreateHexGrid(fliphexconfig);

        int uselength = (hexGrid.length);
        int fullengthadj=0;
        boolean isFlipping = true;
        for (int x = 0; x < uselength - fullengthadj ; x++) {
            for (int y = 0; y <  newhexGrid[x].length; y++) {
                // get the new hex
                Hex    h1 = hexGrid[width - x - 1- fullengthadj][hexGrid[width - x - 1-fullengthadj].length - y - 1];
                Hex h2 = h1;
                Hex newhexGridHex = newhexGrid[x][y];
                // replace the current hex with the new hex
                newhexGrid[x][y] = cropandflip(h2, isFlipping, newhexGridHex );
            }
        }
        hexGrid=newhexGrid;*/
    }

    public Hex flipthehex(Hex changehex, boolean isFlipping, Hex flipdestinationhex) {
        // flip the new hex
        if (isFlipping) {changehex.flip(flipdestinationhex);};

        // change the column/row numbers
        int temp = flipdestinationhex.getColumnNumber();
        changehex.setColumnNumber(temp);

        temp = flipdestinationhex.getRowNumber();
        changehex.setRowNumber(temp);

        // change the hex polygons
        Polygon poly = flipdestinationhex.getHexBorder();
        changehex.setHexBorder(poly);
        poly = flipdestinationhex.getExtendedHexBorder();
        changehex.setExtendedHexBorder(poly);

        return changehex;
    }

    /**
     * Rebuilds the hexgrid when flipping based on the cropped status; should work with all geo maps
     * //ToDo add separate method to recreate hexGrid for non-standard geoboard (usually a HASL map)
     * handle hex height and width issues separately
     * Height
     * if number of columns in map is even then the hex grid will NOT be symetrical
     * if number of columns is odd then hex grid will be symetrical
     * on symetrical map left and right side columns will have the same height configuration - whether top hex in column is full height or half height
     * adjust hex grid by changing value of A1CenterY
     * Width
     * if both left and right edges have same hex width (full hex or half hex) no need to adjust grid
     * if left and right edges have different hex width then adjust grid
     * adjust hex hex grid by changing value of A1CenterX
     */
    public Hex [][] createTempBoardHexGrid(String fliphexconfig) {
        //ToDo test that this.cropconfiguration = fliphexconfig is working properly
        // check configuration - if not symetrical on left and right edges need to revise grid
        if(hexGrid.length % 2 == 0) {  // map edges are not symetrical when hexGrid is even length; need to revise grid
            if (fliphexconfig.contains("LeftHexFullHeight")) {
                this.A1CenterY = this.hexHeight / 2;
            } else {
                this.A1CenterY = 0;
            }
            if (fliphexconfig.contains("FullHexWidth")) {
                this.A1CenterX = fliphexconfig.contains("LeftHalf") ? 0 : this.getHexWidth() / 2;
            }
            this.cropconfiguration = fliphexconfig;
        }
        else if(fliphexconfig.contains("FullHexWidth")) {  // need to test if both left and right are full hexes (if left/right side not cropped will be half hex)
            if (fliphexconfig.contains("LeftHalf")) {  // left edge is not cropped, right edge is cropped and is full width
                this.A1CenterY = fliphexconfig.contains("FullHeight") ? this.hexHeight/2 : 0;
                this.A1CenterX = 0; //this.hexWidth/2;
            }
            else  if (fliphexconfig.contains("RightHalf")) { // right side is not cropped; left side is cropped and is full width
                this.A1CenterY = fliphexconfig.contains("FullHeight") ? this.hexHeight/2 : 0;
                this.A1CenterX = this.hexWidth/2;
                // if right side is not cropped, left cannot be half height when flipped so this case not handled
            }
            else {  // both left and right sides are cropped
                this.A1CenterX = this.hexWidth / 2;
                this.A1CenterY = fliphexconfig.contains("LeftHexFullHeight") ? this.hexHeight/2 : 0;
            }
        }
        this.cropconfiguration = fliphexconfig;
        if(this.cropconfiguration.contains("Offset") && !(this.cropconfiguration.contains("FullHex"))) { A1CenterX=0;}

        // create the hex grid
        Hex [][] newhexGrid = new Hex[this.width][];
        //ToDo test the BFP special cases
        boolean isdwboard = this.getA1CenterY() == -612.75 ? true : false;  // "DW" board test
        if (this.A1CenterY == this.hexHeight/2 || this.A1CenterY == 32.25 || this.A1CenterY == -612.75 || this.A1CenterY == 97.1) {  //extra tests to handle BFP deluxe and DWb boards.
            for (int col = 0; col < this.width; col++) {
                newhexGrid[col] = new Hex[this.height + (col % 2)]; // add 1 if odd
                for (int row = 0; row < this.height + (col % 2); row++) {
                    newhexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, isdwboard), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                for (int row = 0; row < this.height + (col % 2); row++) {
                    newhexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (this.A1CenterY==0){
            int evencol =0;
            for (int col = 0; col < this.width; col++) {
                evencol = col % 2 == 0 ? 1 : 0;
                newhexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                for (int row = 0; row < this.height + evencol; row++) {
                    newhexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                evencol = col % 2 == 0 ? 1 : 0;
                for (int row = 0; row < this.height + evencol; row++) {
                    newhexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }
        else if (this.A1CenterY==65 && this.getMapConfiguration().equals("TopleftHalfHeightEqualRowCount")){
            for (int col = 0; col < this.width; col++) {
                newhexGrid[col] = new Hex[this.height]; // no extra hex added as this config each col has same number of hexes
                for (int row = 0; row < this.height; row++) {
                    newhexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                for (int row = 0; row < this.height; row++) {
                    newhexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }

        return newhexGrid;

    }

    // ToDo uses of this method should be eliminated as further work on new crop/flip methods proceeds
    @Deprecated(since="6.7.1", forRemoval=true)
    /**
     *	This method is intended to be used only to copy geomorphic maps into
     *	a larger map "grid" for VASL. As such, 1) it is assumed the half hex along board
     *	edges are compatible, and 2) the hex/location names from the map that is being
     *	inserted should be used. Other uses will produce unexpected results.
     * @param map the map to insert
     * @param upperLeft the upper left corner of the inserted map should align with this hex
     * @return true if the map was successfully inserted
     */
    public boolean insertMap(Map map, Hex upperLeft) {

        // make sure column start/end halfhexes align - added by DR

        /*if((upperLeft.getColumnNumber()>0 || upperLeft.getRowNumber() >0) &&   // inserting a board in second or greater column
                // ToDo check this
                ((this.cropconfiguration.contains("Normal") && upperLeft.getColumnNumber() % 2 == 0 && map.cropconfiguration.contains("HalfHeight"))  ||  // previous board has full-height "Normal" config in final col/row; new board must match
                (this.cropconfiguration.contains("Normal") && upperLeft.getColumnNumber() % 2 != 0 && !map.cropconfiguration.contains("HalfHeight")) ||   // previous board has full-height "Normal" config in final col/row; new board must match
                (this.cropconfiguration.contains("TopleftHalfHeight") && upperLeft.getColumnNumber() % 2 ==0  && !map.cropconfiguration.contains("HalfHeight")) ||  // previous board has half-height "TopleftHalfHeight" config in final col/row; new board must match
                (this.cropconfiguration.contains("TopleftHalfHeight") && upperLeft.getColumnNumber() % 2 !=0  && map.cropconfiguration.contains("HalfHeight"))      // previous board has half-height "TopleftHalfHeight" config in final col/row; new board must match
                ) ) {  // previous board has full-height "Normal" config in final col; new board must match

            return false;
        }*/
        if((upperLeft.getColumnNumber()>0 || upperLeft.getRowNumber() >0)) {   // inserting a board in second or greater column
            if(this.cropconfiguration.contains("Normal") && upperLeft.getColumnNumber() % 2 == 0 && !(map.cropconfiguration.contains("Normal") || map.cropconfiguration.contains("Topleftfullheight"))) {
                // previous board has full-height "Normal" config in final col; new board must match
                return false;
            }
            else if (this.cropconfiguration.contains("Normal") && upperLeft.getColumnNumber() % 2 != 0 && !map.cropconfiguration.contains("TopleftHalfHeight"))  {
                // previous board has half-height "TopleftHalfHeight" config in final col; new board must match
                return false;
            }
            else if (this.cropconfiguration.contains("TopleftHalfHeight") && upperLeft.getColumnNumber() % 2 ==0  && !map.cropconfiguration.contains("TopleftHalfHeight")) {
                // previous board has half-height "TopleftHalfHeight" config in final col; new board must match
                return false;
            }
            else if (this.cropconfiguration.contains("TopleftHalfHeight") && upperLeft.getColumnNumber() % 2 !=0  && !map.cropconfiguration.contains("Normal")) {
                // previous board has full-height "Normal" config in final col; new board must match
                return false;
            }
        }
        // determine where the upper-left point of the inserted map will be
        int upper=0;
        int left = upperLeft.getCenterLocation().getLOSPoint().x;

        if(upperLeft.getColumnNumber()==0) {
            left=0;
        }
        if(upperLeft.getRowNumber()==0) {
            upper=0;
        }else {
            upper= upperLeft.getCenterLocation().getLOSPoint().y - (map.getHex(0,0).getCenterLocation().getLOSPoint().y);
        }

        if (upper<0) {upper =0;}

        // ensure the map will fit
        if (!onMap(left, upper)) {
            return false;
        }

        // copy the terrain and elevation grids
        for (int x = 0; x < map.gridWidth && x < this.gridWidth; x++) {
            for (int y = 0; y < map.gridHeight && y < this.gridHeight; y++) {
                if (left > 0 || upper > 0){
                    doHalfHexTerrainElevationCheck(map, upperLeft, upper, left, x, y);
                }
                else {
                    terrainGrid[left + x][upper + y] = (char) map.getGridTerrain(x, y).getType();
                    elevationGrid[left + x][upper + y] = (byte) map.getGridElevation(x, y);
                }
            }
        }

        //reset due to cropping if any - but only for first board
        if(left==0 && upper==0) {
            this.A1CenterX = this.cropconfiguration.contains("FullHex") ? getHexWidth()/2 : map.A1CenterX;
            this.A1CenterY = map.getA1CenterY();
            this.cropconfiguration =map.cropconfiguration;
            // ToDo delete flipconfigyration reference as it no longer uses HalfHeight value
            if (this.cropconfiguration.contains("HalfHeight") || map.flipconfiguration.contains("HalfHeight")) {
                //need to redo the VASLMap hexgrid
                int evencol = 0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }

                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
                this.flipconfiguration = map.flipconfiguration;
            }
            if (map.flipconfiguration =="FulltoHalfWidth") {  // need to handle halftofull and odd even col
                //need to redo the VASLMap hexgrid
                A1CenterX=0;
                int evencol = 0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if odd
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }

                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
                this.flipconfiguration = map.flipconfiguration;
            } else if(map.flipconfiguration =="HalftoFullWidth") {
                //need to redo the VASLMap hexgrid
                A1CenterX=hexWidth/2;
                int evencol = 0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if odd
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }

                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
                this.flipconfiguration = map.flipconfiguration;
            } else if(map.flipconfiguration =="HalftoFullHeight") {
                //need to redo the VASLMap hexgrid
                A1CenterX = this.cropconfiguration.contains("FullHex") ? this.hexWidth/2 : 0;
                int evencol = 0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if odd
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }

                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
                this.flipconfiguration = map.flipconfiguration;
            }/*else if (map.A1CenterY==32.5 && map.cropconfiguration.contains("ROadjustment")) {
                //need to redo the VASLMap hexgrid
                this.cropconfiguration = map.cropconfiguration;
                int evencol = 0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    hexGrid[col] = new Hex[this.height + evencol];
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }

                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    for (int row = 0; row < this.height; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
            }*/
        }

        // copy the hex grid
        int hexRow = upperLeft.getRowNumber();
        int hexCol = upperLeft.getColumnNumber();
        for (int x = 0; x < map.hexGrid.length && x < this.hexGrid.length; x++) {
            for (int y = 0; y < map.hexGrid[x].length && y < this.hexGrid[x].length; y++) {
                if (hexRow > 0 || hexCol > 0){
                    doHalfHexCheck(map, upperLeft, x, y);
                }
                else {
                    hexGrid[x + hexCol][y + hexRow].copy(map.getHex(x, y));
                }
            }
        }

        // need to rebuild the hillocks
        buildHillocks();

        return true;
    }

    // ToDo uses of this method should be eliminated as further work on new crop/flip methods proceeds
    @Deprecated(since="6.7.1", forRemoval=true)
    // added to handle one board HASL maps
    public boolean insertOneMap(Map map) {

        // copy the terrain and elevation grids
        for (int x = 0; x < map.gridWidth && x < this.gridWidth; x++) {
            for (int y = 0; y < map.gridHeight && y < this.gridHeight; y++) {

                terrainGrid[x][y] = (char) map.getGridTerrain(x, y).getType();
                elevationGrid[x][y] = (byte) map.getGridElevation(x, y);
            }
        }

        // reset due to cropping if any
        this.A1CenterX=map.A1CenterX;
        this.A1CenterY=map.getA1CenterY();
        // copy the hex grid
        if (map.A1CenterY==0) {
            //need to redo the VASLMap hexgrid
            this.cropconfiguration =map.cropconfiguration;

            int evencol =0;
            for (int col = 0; col < this.width; col++) {
                evencol = col % 2 == 0 ? 1 : 0;
                hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                for (int row = 0; row < this.height + evencol; row++) {
                    hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                evencol = col % 2 == 0 ? 1 : 0;
                for (int row = 0; row < this.height + evencol; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        } else if (map.A1CenterY==32.5 && map.cropconfiguration.contains("ROadjustment")){
            //need to redo the VASLMap hexgrid
            this.cropconfiguration =map.cropconfiguration;
            int evencol =0;
            for (int col = 0; col < this.width; col++) {
                evencol = col % 2 == 0 ? 0 : 1;
                hexGrid[col] = new Hex[this.height + evencol];
                for (int row = 0; row < this.height + evencol; row++) {
                    hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                }
            }

            // reset the hex locations to map grid
            for (int col = 0; col < this.width; col++) {
                for (int row = 0; row < this.height; row++) {
                    hexGrid[col][row].resetHexsideLocationNames();
                }
            }
        }

        for (int x = 0; x < map.hexGrid.length && x < this.hexGrid.length; x++) {
            for (int y = 0; y < map.hexGrid[x].length && y < this.hexGrid[x].length; y++) {

                hexGrid[x][y].copy(map.getHex(x, y));

            }
        }

        // need to rebuild the hillocks
        buildHillocks();

        return true;
    }

    // ToDo uses of this method should be eliminated as further work on new crop/flip methods proceeds
    @Deprecated(since="6.7.1", forRemoval=true)
    /**
     *	use this method to copy non-geomorphic maps into
     *	a larger map "grid" for VASL. As such, 1) it is assumed the half hex along board
     *	edges are compatible, and 2) the hex/location names from the map that is being
     *	inserted should be used. Other uses will produce unexpected results.
     * @param map the map to insert
     * @param upperLeft the upper left corner of the inserted map should align with this hex
     * @return true if the map was successfully inserted
     */
    public boolean insertNonGeoMap(Map map, Hex upperLeft) {

        // make sure column start/end halfhexes align - added by DR

        if((upperLeft.getColumnNumber()>0 || upperLeft.getRowNumber() >0)) {   // inserting a board in second or greater column
            if(this.cropconfiguration.contains("Normal") && upperLeft.getColumnNumber() % 2 == 0 && !(map.cropconfiguration.contains("Normal") || map.cropconfiguration.contains("Topleftfullheight"))) {
                // previous board has full-height "Normal" config in final col; new board must match
                return false;
            }
            else if (this.cropconfiguration.contains("Normal") && upperLeft.getColumnNumber() % 2 != 0 && !map.cropconfiguration.contains("TopleftHalfHeight"))  {
                // previous board has half-height "TopleftHalfHeight" config in final col; new board must match
                return false;
            }
            else if (this.cropconfiguration.contains("TopleftHalfHeight") && upperLeft.getColumnNumber() % 2 ==0  && !map.cropconfiguration.contains("TopleftHalfHeight")) {
                // previous board has half-height "TopleftHalfHeight" config in final col; new board must match
                return false;
            }
            else if (this.cropconfiguration.contains("TopleftHalfHeight") && upperLeft.getColumnNumber() % 2 !=0  && !map.cropconfiguration.contains("Normal")) {
                // previous board has full-height "Normal" config in final col; new board must match
                return false;
            }
        }

        // determine where the upper-left point of the inserted map will be
        int upper=0;
        int left = upperLeft.getCenterLocation().getLOSPoint().x;

        if(upperLeft.getColumnNumber()==0) {
            left=0;
        }
        if(upperLeft.getRowNumber()==0) {
            upper=0;
        }else {
            if (map.cropconfiguration.contains("ROadjustment")){
                upper = upperLeft.getCenterLocation().getLOSPoint().y - ((map.getHex(0, 0).getCenterLocation().getLOSPoint().y)/2);
            } else {
                upper = upperLeft.getCenterLocation().getLOSPoint().y - (map.getHex(0, 0).getCenterLocation().getLOSPoint().y);
            }
        }

        if (upper<0) {upper =0;}

        // ensure the map will fit
        if (!onMap(left, upper)) {
            return false;
        }

        // copy the terrain and elevation grids
        for (int x = 0; x < map.gridWidth && x < this.gridWidth; x++) {
            for (int y = 0; y < map.gridHeight && y < this.gridHeight; y++) {

                terrainGrid[left + x][upper + y] = (char) map.getGridTerrain(x, y).getType();
                elevationGrid[left + x][upper + y] = (byte) map.getGridElevation(x, y);
            }
        }

        //reset due to cropping if any - but only for first board
        if(left==0 && upper==0) {
            this.A1CenterX = map.A1CenterX;
            this.A1CenterY = map.getA1CenterY();
            this.cropconfiguration =map.cropconfiguration;
            if (this.cropconfiguration.contains("HalfHeight")) {
                //need to redo the VASLMap hexgrid
                int evencol = 0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if even
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }

                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 1 : 0;
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
            }
            if (map.flipconfiguration =="FulltoHalfWidth") {  // need to handle halftofull and odd even col
                //need to redo the VASLMap hexgrid
                A1CenterX=0;
                int evencol = 0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if odd
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }

                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
            } else if(map.flipconfiguration =="HalftoFullWidth") {
                //need to redo the VASLMap hexgrid
                A1CenterX=hexWidth/2;
                int evencol = 0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    hexGrid[col] = new Hex[this.height + evencol]; // add 1 if odd
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }

                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
            } else if (map.A1CenterY==32.5 && map.cropconfiguration.contains("ROadjustment")) {
                //need to redo the VASLMap hexgrid
                this.cropconfiguration = map.cropconfiguration;
                int evencol = 0;
                for (int col = 0; col < this.width; col++) {
                    evencol = col % 2 == 0 ? 0 : 1;
                    hexGrid[col] = new Hex[this.height + evencol];
                    for (int row = 0; row < this.height + evencol; row++) {
                        hexGrid[col][row] = new Hex(col, row, getGEOHexName(col, row, false, false), getHexCenterPoint(col, row), hexHeight, hexWidth, this, 0, terrainList[0]);
                    }
                }

                // reset the hex locations to map grid
                for (int col = 0; col < this.width; col++) {
                    for (int row = 0; row < this.height; row++) {
                        hexGrid[col][row].resetHexsideLocationNames();
                    }
                }
            }
        }

        // copy the hex grid
        int hexRow = upperLeft.getRowNumber();
        int hexCol = upperLeft.getColumnNumber();
        for (int x = 0; x < map.hexGrid.length && x < this.hexGrid.length; x++) {
            for (int y = 0; y < map.hexGrid[x].length && y < this.hexGrid[x].length; y++) {

                hexGrid[x + hexCol][y + hexRow].copy(map.getHex(x, y));

            }
        }

        // need to rebuild the hillocks
        buildHillocks();

        return true;
    }

    private void doHalfHexCheck(Map map, Hex upperLeft, int x, int y){
        if (upperLeft.getRowNumber() > 0 && y == 0) {   // a new board is being added below an existing one
            if (map.getHex(x, y).getHexCenter().getY() == 0){
                Hex firsthalfhex = hexGrid[x][upperLeft.getRowNumber()]; //.copy(map.getHex(x, y));
                Hex secondhalfhex = map.getHex(x, y);
                Terrain firstTerrain = firsthalfhex.getCenterLocation().getTerrain();
                Terrain secondTerrain = secondhalfhex.getCenterLocation().getTerrain();
                if (secondTerrain.isOpen()){ // use firstTerrain
                    // skip
                }
                else { // use secondTerrain
                    hexGrid[x + upperLeft.getColumnNumber()][y + upperLeft.getRowNumber()].copy(map.getHex(x, y));
                }

            }

        }
        else {
            hexGrid[x + upperLeft.getColumnNumber()][y + upperLeft.getRowNumber()].copy(map.getHex(x, y));
        }
    }

    private void doHalfHexTerrainElevationCheck(Map map, Hex upperLeft, int upper, int left, int x, int y){
        int cropadjx = 0, cropadjy = 0;
        if (upperLeft.getRowNumber() > 0 && y == 0 && !map.cropconfiguration.equals("FullHex")) {   // a new board is being added below an existing one
            if (this.gridToHex(x, y).getHexCenter().getY() == 0) {  // column is half-hex at top
                Terrain firsthalfterrain = getGridTerrain(left + x, upper - 2 + y);
                int firsthalfelevation = getGridElevation(left + x, upper - 2 + y);
                if (!firsthalfterrain.isOpen()) {
                    terrainGrid[left + x][upper + y] = terrainGrid[left + x][upper - 2 + y];
                } else {
                    terrainGrid[left + x][upper + y] = (char) map.getGridTerrain(x, y).getType();
                }
                if (!(firsthalfelevation == 0)) {
                    elevationGrid[left + x][upper + y] = elevationGrid[left + x][upper - 2 + y];
                } else {
                    elevationGrid[left + x][upper + y] = (byte) map.getGridElevation(x, y);
                }
            }
        }
        else {
            terrainGrid[left + x][upper + y] = (char) map.getGridTerrain(x, y).getType();
            elevationGrid[left + x][upper + y] = (byte) map.getGridElevation(x, y);
        }
        if (upperLeft.getColumnNumber() > 0 && x == 0 && !map.cropconfiguration.equals("Fullhex")) {   // a new board is being added to the right of an existing one
            if (this.gridToHex(x, y).getHexCenter().getX() == 0) {  // row is half-hex on left side
                Terrain firsthalfterrain = getGridTerrain(left - 1 + x, upper + y);
                int firsthalfelevation = getGridElevation(left - 1 + x, upper + y);
                if (!firsthalfterrain.isOpen()) {
                    terrainGrid[left + x][upper + y] = terrainGrid[left - 1 + x][upper + y];
                } else {
                    terrainGrid[left + x][upper + y] = (char) map.getGridTerrain(x, y).getType();
                }
                if (!(firsthalfelevation == 0)) {
                    elevationGrid[left + x][upper + y] = elevationGrid[left - 1 + x][upper + y];
                } else {
                    elevationGrid[left + x][upper + y] = (byte) map.getGridElevation(x, y);
                }
            }
        }
        //else {
        //    terrainGrid[left + x][upper + y] = (char) map.getGridTerrain(x, y).getType();
        //    elevationGrid[left + x][upper + y] = (byte) map.getGridElevation(x, y);
        //}
    }

    // ToDo uses of this method should be eliminated as further work on new crop/flip methods proceeds
    @Deprecated(since="6.7.1", forRemoval=true)
    /**
     * Crops the board to the points in the map grid. Note that the "corners" of the cropped map must create
     * a map where the center point of the top left hex is on the map
     * @param upperLeft upper left corner of the map grid
     * @param lowerRight the lower-right corner of the map grid
     * @return the cropped map or null if invalid
     */
    public Map  crop(Point upperLeft, Point lowerRight, int offsetsize, double passA1centerx, double passA1centery){ // passboardgridconfig, String passcropgridconfig){

        int localGridWidth = lowerRight.x - upperLeft.x;
        int localGridHeight = lowerRight.y - upperLeft.y;

        String passboardgridconfig="";
        String passcropgridconfig="";
        // need to reset some map values in order to properly create the hex grid
        int offadj = 0; int fullhexadj=0;
        // the next line is necessary hack when cropping to full hex as crop bound (which is used for upperLeft.x) is right on hex border and produces inconsistent results so push to hex center
        if (passcropgridconfig.contains("FullHex") && !(passcropgridconfig.contains("LeftHalf"))) {fullhexadj= (int) hexWidth/2;}
        offadj=fullhexadj-offsetsize;
        if(upperLeft.x==0){offadj=0;}
        Hex upperLeftHex = gridToHex(upperLeft.x + fullhexadj, upperLeft.y);
        int localHexWidth =0;
        if(passcropgridconfig.contains("FullHex")) {
            //upperLeftHex = gridToHex(upperLeft.x + fullhexadj + offadj, upperLeft.y);
            this.A1CenterX= hexWidth/2;
            if(lowerRight.x == this.getGridWidth()) {  // right edge not cropped
                localHexWidth = this.width - (upperLeftHex.getColumnNumber());
            } else if (upperLeft.x<=0) {  // left edge not cropped
                Hex lowerRightHex=gridToHex(lowerRight.x  - (int) hexWidth/2 +offadj, lowerRight.y-1 );
                localHexWidth=lowerRightHex.getColumnNumber()+1;
            } else {
                localHexWidth = (int) Math.round((double) localGridWidth / hexWidth);
            }
        } else {
            if (passcropgridconfig.contains("LeftHalf")) {A1CenterX = 0;}
            if (localGridWidth == this.getGridWidth()) {
                localHexWidth = this.getWidth();
            } else {
               localHexWidth = (int) Math.round((double) localGridWidth / hexWidth) + 1;   // geo config adj
            }
        }
        int localHexHeight = (int) Math.round((double)localGridHeight / hexHeight);
        // determine if upperLeftHex is half height or full height
        String uplheight = getheightupperLeftHex(upperLeftHex, passboardgridconfig);
        passcropgridconfig = passcropgridconfig + uplheight;
        /*if (!(upperLeftHex.getColumnNumber() %2 ==0) && A1CenterY !=65) {
            passcropgridconfig= passcropgridconfig + "TopleftHalfHeight";
            A1CenterY = 0;
        }*/

        /*if (passcropgridconfig.contains("ROadjustment")) {
            passcropgridconfig += "ROadjustment";
        }*/

        // set cropconfiguration to handle special cases (offset A row (ie RB, RO, DaE) : equal rows in every col (ie DaE))
        if(this.cropconfiguration.contains("EqualRowCount") && !passcropgridconfig.contains("EqualRowCount") ) {passcropgridconfig = passcropgridconfig + "EqualRowCount";}
        if(this.cropconfiguration.contains("Offset")) { passcropgridconfig=passcropgridconfig + "Offset";}
        boolean isCropping = true;
        Map newMap = new Map(hexWidth, hexHeight, localHexWidth, localHexHeight, A1CenterX, A1CenterY, localGridWidth, localGridHeight, terrainNameMap, passboardgridconfig, passcropgridconfig, isCropping);

        // copy the terrain and elevation grids
        for(int x = 0; x < newMap.gridWidth && x < gridWidth; x++) {
            for(int y = 0; y < newMap.gridHeight && y + upperLeft.y < gridHeight; y++){
                if(x >=0) { // final RB adjustment - upperLeft.x will be a small negative if cropping to fullhex but keeping row A due to offset;
                    newMap.terrainGrid[x][y] = terrainGrid[x][y + upperLeft.y];
                    newMap.elevationGrid[x][y] = elevationGrid[x][y + upperLeft.y];
                }
            }
        }
        // adjust hex grid if cropping an x-offset board
        this.cropconfiguration =passcropgridconfig;

        //copy the hex grid
        for (int x = 0; x < newMap.hexGrid.length; x++) {
            for (int y = 0; y < newMap.hexGrid[x].length; y++) {
                if (offsetsize<=0) {
                    newMap.hexGrid[x][y] = (hexGrid[x + upperLeftHex.getColumnNumber()][y + upperLeftHex.getRowNumber()]);
                } else {
                    int evencol =0;
                    if(this.cropconfiguration.contains("ROadjustment") && !(this.cropconfiguration.contains("EqualRowCount"))){
                        evencol = x % 2 == 0 ? 0 : -1;}
                    newMap.hexGrid[x][y] = (hexGrid[x + upperLeftHex.getColumnNumber()][y + upperLeftHex.getRowNumber()+ evencol]);

                }
            }
        }
        //newMap.cropped=true;
        return newMap;
    }

    // ToDo uses of this method should be eliminated as further work on new crop/flip methods proceeds
    @Deprecated(since="6.7.1", forRemoval=true)
    private String getheightupperLeftHex(Hex upperLeftHex, String passboardgridconfig){
        String returnstring = "";
        int oddevencol = upperLeftHex.getColumnNumber() % 2 == 0 ? 0 : 1;
        int oddevenrow = upperLeftHex.getRowNumber() % 2 == 0 ? 0 : 1;
        if (passboardgridconfig.contains("TopleftHalfHeight")) {  //RO is currently only known board
            switch (oddevencol) {
                case 0: // even col - first col is "0" - will always be full height unless first row
                    switch (upperLeftHex.getRowNumber()) {
                        case 0: // half height
                            returnstring = "TopleftHalfHeight";
                            break;
                        default:
                            returnstring = "Topleftfullheight";
                            break;
                    }
                    break;
                case 1:
                    switch (oddevenrow) {  // result will vary depending on row value
                        case 0:
                            returnstring = "TopleftHalfHeight";
                            break;
                        case 1:
                            returnstring = "Topleftfullheight";
                            break;
                    }
                    break;
            }
        }
        else {
            switch (oddevencol) {
                case 0:
                    returnstring = "Topleftfullheight";
                    break;
                case 1:
                    returnstring = "TopleftHalfHeight";
                    break;
            }
        }
        return returnstring;
    }

    /**
     * Set the hexes with slopes
     * @param slopes the slopes
     */
    public void setSlopes(Slopes slopes) {
        for(java.util.Map.Entry<String, boolean[]> hex : slopes.getAllSlopes().entrySet()){
            if(getHex(hex.getKey()) != null){
                getHex(hex.getKey()).setSlopes(hex.getValue());
            }
        }
    }

    // code added by DR to enable RB rr embankments and Partial Orchards
    /**
     * Set the hexes with rr embankments
     */
    public void setRBrrembankments(RBrrembankments RBrrembankments) {
        for(java.util.Map.Entry<String, boolean[]> hex : RBrrembankments.getAllSpecialHexsides().entrySet()){
            if(getHex(hex.getKey()) != null){
                // trap errors to enable cropping
                try {
                getHex(hex.getKey()).setRBrrembankments(hex.getValue());
                }
                catch (Exception e) {

                }

            }
        }
    }
    public void setPartialOrchards(PartialOrchards partialOrchards) {
        for(java.util.Map.Entry<String, boolean[]> hex : partialOrchards.getAllSpecialHexsides().entrySet()){
            if(getHex(hex.getKey()) != null){
                // trap errors to enable cropping
                try {
                    getHex(hex.getKey()).setPartialOrchards(hex.getValue());
                }
                catch (Exception e) {

                }

            }
        }

    }
    // method added by DR to handle LOS across RB rrembankments and Partial Orchards
    public boolean checkRBrrembankments (LOSStatus status,LOSResult result, HashSet<Integer> hexsides) {
        Terrain checkhexside;
        //for (Integer hexside : hexsides) {
            // get Terrain for hexside crossed by LOS
        int hexside=status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow));
        if (hexside!=-1) {
            boolean[] rrembanks = new boolean[6];
            rrembanks = status.currentHex.getRBrrembankments();
            if (rrembanks[hexside]) {
                checkhexside = status.currentHex.getHexsideTerrain(hexside);
                if (checkhexside != null) {
                    // if Terrain is RB rrembankment then check if blocks LOS
                    if (checkhexside.isHexsideTerrain() && checkhexside.getName().contains("Rrembankment")) {
                        // target elevation must > source if in entrenchment
                        if (status.source.getTerrain().isEntrenchmentTerrain()) {
                            if (status.range > 1 && status.targetElevation <= status.sourceElevation) {
                                status.blocked = true;
                                status.reason = "Unit in entrenchment cannot see over hexside terrain to non-adjacent lower target (B27.2)";
                                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                return true;
                            }
                        } else if (status.target.getTerrain().isEntrenchmentTerrain()) {
                            if (status.range > 1 && status.targetElevation >= status.sourceElevation) {
                                status.blocked = true;
                                status.reason = "Cannot see non-adjacent unit in higher elevation entrenchment over hexside terrain (B27.2)";
                                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                return true;
                            }
                        }
                        // handle cellars
                        else if (status.source.getTerrain().isCellar()) {
                            if (status.range != 1 && status.rangeToSource == 1 && status.targetElevation <= status.sourceElevation + 1) {
                                status.blocked = true;
                                status.reason = "Unit in cellar cannot see over hexside terrain to non-adjacent target (O6.3)";
                                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                return true;
                            }
                        } else if (status.target.getTerrain().isCellar()) {
                            if (status.range != 1 && status.rangeToTarget == 1 && status.targetElevation + 1 >= status.sourceElevation) {
                                status.blocked = true;
                                status.reason = "Unit in cellar cannot be seen over hexside terrain by non-adjacent target (O6.3)";
                                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                return true;
                            }
                        } else {
                            // should we ignore the hexside terrain?
                            if (!status.currentHex.equals(status.sourceHex)) {
                                boolean ignore =
                                        isIgnorableHexsideTerrain(status.sourceHex, status.currentHex.getNearestLocation(status.currentCol, status.currentRow), status.result.getSourceExitHexspine(), status) ||
                                                isIgnorableHexsideTerrain(status.targetHex, status.currentHex.getNearestLocation(status.currentCol, status.currentRow), status.result.getTargetEnterHexspine(), status);

                                if (!ignore) {

                                    // RB rrembankment is not part of firer or target hex
                                    if (!status.currentHex.equals(status.targetHex)) {
                                        // RB rrembankment must be on opposite side of adjacent hex to block LOS
                                        Hex oppositeHex = getAdjacentHex(status.currentHex, hexside);
                                        if (!oppositeHex.equals(status.sourceHex) && !oppositeHex.equals((status.targetHex))) {
                                            if (status.groundLevel == status.sourceElevation && status.groundLevel == status.targetElevation && !status.slopes) {
                                                status.blocked = true;
                                                status.reason = "Intervening hexside terrain (B9.2)";
                                                result.setBlocked(status.currentCol, status.currentRow, status.reason);
                                                return true;
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // no hexsides are blocking LOS
        return false;
    }
    public boolean checkPartialOrchards (LOSStatus status,LOSResult result, HashSet<Integer> hexsides) {
        Terrain checkhexside;


        // get Terrain for hexside crossed by LOS
        int hexside=status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow));
        if (hexside!=-1) {

            boolean[] partialorchards = new boolean[6];
            partialorchards = status.currentHex.getPartialOrchards();
            if (partialorchards[hexside]) {
                checkhexside = status.currentHex.getHexsideTerrain(hexside);
                if (checkhexside != null) {
                    // if Terrain is Partial Orchard then check if blocks/hinders LOS
                    if (checkhexside.isHexsideTerrain() && checkhexside.getName().contains(PARTIALORCHARD)) {
                        // check if blind hex
                        // special case for Dinant partial hexes over water
                        int heightadj = 0;
                        if (status.currentTerrain.getName().contains("Water")) {
                            status.groundLevel += 1;
                        }
                        status.currentTerrain = getTerrain(PARTIALORCHARD);
                        //status.currentTerrain.setName("");
                        status.currentTerrainHgt = status.currentTerrain.getHeight();
                        int[] ExitHexsides = status.getExitFromCenterHexsides();
                        if (ExitHexsides[0] != -1) {
                            result.setSourceExitHexspine(ExitHexsides[0]);
                        }
                        if (checkHexsideTerrainRule(status, result)) {
                            return true;
                        }

                    }
                }
            }
        }
            //}
        //}
        // no hexsides are blocking LOS
        return false;
    }
    // method added by DR to handle LOS along/across Rowhouse and Interior Factory Walls
    public boolean checkRowhouseFactoryWallAndBreach(LOSStatus status, LOSResult result) {
        // must be rowhouse wall or IFW or gutted building wall to get here
        double sourceadj=0;
        double targetadj=0;
        if (status.currentTerrain.getName().contains("Gutted Building Wall") && (status.currentHex == status.sourceHex || status.currentHex == status.targetHex)) {
            return false; // Not blocked if we are the source or target hex
        }
        if (status.source.getTerrain().isRooftop() && status.source.getLevelInHex() !=1) {
            sourceadj = -1;
        }
        if (status.target.getTerrain().isRooftop() && status.target.getLevelInHex() !=1) {
            targetadj=-1;
        }
        // add last test for breach
        if (status.currentTerrain.getName().contains("Interior Factory Wall") || status.currentTerrain.getName().contains("Rowhouse Wall")){
            if (status.vaslGameInterface.getHexside(status.currentHex) != null) {
                CounterMetadata counter = status.vaslGameInterface.getHexside((status.currentHex));
                if (counter.getName().contains("Breach") && counter.getHexside() == status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow))) {
                    status.currentTerrain = getTerrain("Breach");
                }
            }
        }

        if (status.currentTerrain.getName().contains("Breach")){
             // if Breached return false as true implies blocked
             if(checkBreachApplies(status, result, status.currentHex.getNearestLocation(status.currentCol, status.currentRow))) {
                 return false;
             };
        }

        if (status.currentTerrain.getName().contains("Interior Factory Wall") && (result.isLOSis60Degree() | result.isLOSisHorizontal()) ) {
            // special case of LOS along IFW
            int firsthexside = result.getSourceExitHexspine() + 1;
            if (firsthexside >= 6) {
                firsthexside = firsthexside - 6;
            }
            int secondhexside = firsthexside + 3;
            if (secondhexside >= 6) {
                secondhexside = secondhexside - 6;
            }

            if (!status.currentHex.equals(status.sourceHex) && !status.currentHex.equals(status.targetHex)) {

                if((status.currentTerrain.equals(status.currentHex.getHexsideTerrain(firsthexside)) || status.currentTerrain.equals(status.currentHex.getHexsideTerrain(secondhexside)))&& status.rangeToSource%2!=0){
                    Hex altHex;
                    int firstvertexside;
                    int secondvertexside;
                    int thirdvertexside;
                    int fourthvertexside;
                    if (status.currentTerrain.equals(status.currentHex.getHexsideTerrain(firsthexside)) && (status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow))== firsthexside)) {
                        altHex = getAdjacentHex(status.currentHex, firsthexside);
                        firstvertexside=firsthexside-1;
                        secondvertexside=firsthexside+1;
                        thirdvertexside= secondhexside-1;
                        fourthvertexside=secondhexside+1;
                    } else if (status.currentTerrain.equals(status.currentHex.getHexsideTerrain(secondhexside))&& (status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow))== secondhexside)){
                        altHex = getAdjacentHex(status.currentHex, secondhexside);
                        firstvertexside=secondhexside-1;
                        secondvertexside=secondhexside+1;
                        thirdvertexside= firsthexside-1;
                        fourthvertexside=firsthexside+1;
                    }
                    else {
                        return false;
                    }
                    if( firstvertexside==-1) { firstvertexside=5;}
                    if( firstvertexside==6) { firstvertexside=0;}
                    if( secondvertexside==-1) { secondvertexside=5;}
                    if( secondvertexside==6) { secondvertexside=0;}
                    if( thirdvertexside==-1) { thirdvertexside=5;}
                    if( thirdvertexside==6) { thirdvertexside=0;}
                    if( fourthvertexside==-1) { fourthvertexside=5;}
                    if( fourthvertexside==6) { fourthvertexside=0;}

                    // LOS is blocked along an Interior Factory Wall UNLESS from Rooftop or higher and one of the IFW hexes is roofless or both on rooftop or higher elevation
                    if ((status.groundLevel + status.currentTerrainHgt <= status.sourceElevation + sourceadj ||
                            status.groundLevel + status.currentTerrainHgt <= status.targetElevation + targetadj) && (status.currentHex.getCenterLocation().getTerrain().getName().contains("Roofless") || altHex.getCenterLocation().getTerrain().getName().contains("Roofless"))) {
                        // need to check now for IFW connected to IFW along hexside; these will block LOS
                        Terrain ter1 = status.currentHex.getHexsideTerrain(firstvertexside);
                        Terrain ter2 = status.currentHex.getHexsideTerrain(secondvertexside);
                        Terrain ter3 = status.currentHex.getHexsideTerrain(thirdvertexside);
                        Terrain ter4 = status.currentHex.getHexsideTerrain(fourthvertexside);

                        if(( ter1 != null && status.currentHex.getHexsideTerrain(firstvertexside).isRowhouseFactoryWallOrBreach() && !(status.sourceHex.equals(getAdjacentHex(status.currentHex, firstvertexside)) || status.targetHex.equals(getAdjacentHex(status.currentHex, firstvertexside)) )) ||
                                ( ter2 !=null && status.currentHex.getHexsideTerrain(secondvertexside).isRowhouseFactoryWallOrBreach() && !(status.sourceHex.equals(getAdjacentHex(status.currentHex, secondvertexside)) || status.targetHex.equals(getAdjacentHex(status.currentHex, secondvertexside)) )) ||
                                ( ter3 !=null && status.currentHex.getHexsideTerrain(thirdvertexside).isRowhouseFactoryWallOrBreach() && !(status.sourceHex.equals(getAdjacentHex(altHex, thirdvertexside)) || status.targetHex.equals(getAdjacentHex(altHex, thirdvertexside)) )) ||
                                ( ter4 !=null && status.currentHex.getHexsideTerrain(fourthvertexside).isRowhouseFactoryWallOrBreach() && !(status.sourceHex.equals(getAdjacentHex(altHex, fourthvertexside))  || status.targetHex.equals(getAdjacentHex(altHex, fourthvertexside)) ))) {
                            if(isBlindHex(status, status.currentTerrainHgt)) {
                                return true;
                            }
                            else {
                                return false;
                            }
                        }
                        return false;
                    } else if (status.groundLevel + status.currentTerrainHgt <= status.sourceElevation + sourceadj || status.groundLevel + status.currentTerrainHgt <= status.targetElevation + targetadj) {
                        return false;
                    } else {
                        return true;
                    }
                    // }
                }
                else {
                    // have to handle IFW here because can't call getAdjacentHex from within isBlindHex
                    // deal with rooftop los across IFW DR
                    int firstvertexside=firsthexside-1;
                    int secondvertexside=firsthexside+1;
                    int thirdvertexside=secondhexside-1;
                    int fourthvertexside=secondhexside+1;
                    if( firstvertexside==-1) { firstvertexside=5;}
                    if( firstvertexside==6) { firstvertexside=0;}
                    if( secondvertexside==-1) { secondvertexside=5;}
                    if( secondvertexside==6) { secondvertexside=0;}
                    if( thirdvertexside==-1) { thirdvertexside=5;}
                    if( thirdvertexside==6) { thirdvertexside=0;}
                    if( fourthvertexside==-1) { fourthvertexside=5;}
                    if( fourthvertexside==6) { fourthvertexside=0;}
                    // need to check now for IFW connected to IFW along hexside; these will block LOS
                    Terrain ter1 = status.currentHex.getHexsideTerrain(firstvertexside);
                    Terrain ter2 = status.currentHex.getHexsideTerrain(secondvertexside);
                    Terrain ter3 = status.currentHex.getHexsideTerrain(thirdvertexside);
                    Terrain ter4 = status.currentHex.getHexsideTerrain(fourthvertexside);
                    boolean sourcehexsidetest= (status.currentHex.equals(getAdjacentHex(status.sourceHex, status.sourceExitHexsides[0])) || status.currentHex.equals(getAdjacentHex(status.sourceHex, status.sourceExitHexsides[1])));
                    boolean targethexsidetest= (status.currentHex.equals(getAdjacentHex(status.targetHex, status.targetEnterHexsides[0])) || status.currentHex.equals(getAdjacentHex(status.targetHex, status.targetEnterHexsides[1])));
                    if(status.source.getTerrain().isRooftop()  && (status.rangeToSource==0 | (status.rangeToSource==1 && sourcehexsidetest ))) {

                        return false;
                    }
                    else if(status.target.getTerrain().isRooftop() && (status.rangeToTarget==0 | (status.rangeToTarget==1 && targethexsidetest))) {
                        return false;
                    }
                    else if((status.source.getTerrain().isRooftop() || status.target.getTerrain().isRooftop()) && status.rangeToSource%2==0 && ter1==null && ter2==null && ter3==null && ter4==null ) {
                        return false;
                    }
                    // moved code below from checkHexsideTerrainRule to keep all rowhouse/IF walls in one method
                    else if (  //now deal with all non-special situations
                        //higher than both source/target
                            (status.groundLevel + status.currentTerrainHgt > status.sourceElevation + sourceadj &&
                                    status.groundLevel + status.currentTerrainHgt > status.targetElevation + targetadj) ||
                                    //same height as both source/target, but 1/2 level
                                    (status.groundLevel + status.currentTerrainHgt == status.sourceElevation + sourceadj &&
                                            status.groundLevel + status.currentTerrainHgt == status.targetElevation + targetadj &&
                                            !(status.source.getTerrain().isRooftop() && status.target.getTerrain().isRooftop()) &&
                                            status.currentTerrain.isHalfLevelHeight()) ||
                                    //same height as higher source/target, but other is lower
                                    (status.groundLevel + status.currentTerrainHgt == Math.max(status.sourceElevation + sourceadj, status.targetElevation + targetadj) &&
                                            status.groundLevel + status.currentTerrainHgt > Math.min(status.sourceElevation + sourceadj, status.targetElevation + targetadj))
                            ) {
                        return true;
                    }
                    // otherwise check for blind hexes
                    else if (isBlindHex(status, status.currentTerrainHgt)) {
                        return true;
                    }
                }
            }
            else {
                // deal with rooftop los across IFW DR
                if(status.currentHex.equals(status.sourceHex) && status.source.getTerrain().isRooftop() ) { // && status.rangeToSource==0) {  // | (status.rangeToSource==1 && sourcehexsidetest ))) {
                    return false;
                }
                else if(status.currentHex.equals(status.targetHex) && status.target.getTerrain().isRooftop()) {  //&& status.rangeToTarget==0) {  // | (status.rangeToTarget==1 && targethexsidetest))) {
                    return false;
                }
                else {
                    if(status.currentHex.equals(status.sourceHex) ){
                        if( status.sourceExitHexsides[0]!=-1){
                            if (status.currentHex.getHexsideTerrain(status.sourceExitHexsides[0]) != null) {
                                if (status.currentHex.getHexsideTerrain(status.sourceExitHexsides[0]).equals(status.currentTerrain)) {
                                    return true;
                                }
                            }
                        }
                        if( status.sourceExitHexsides[1]!=-1) {
                            if (status.currentHex.getHexsideTerrain(status.sourceExitHexsides[1]) != null) {
                                if (status.currentHex.getHexsideTerrain(status.sourceExitHexsides[1]).equals(status.currentTerrain)) {
                                    return true;
                                }
                            }
                        }
                        return false;
                    }
                    else {
                        if( status.targetEnterHexsides[0]!=-1){
                            if (status.currentHex.getHexsideTerrain(status.targetEnterHexsides[0]) != null) {
                                if (status.currentHex.getHexsideTerrain(status.targetEnterHexsides[0]).equals(status.currentTerrain)) {
                                    return true;
                                }
                            }
                        }
                        if( status.targetEnterHexsides[1]!=-1) {
                            if (status.currentHex.getHexsideTerrain(status.targetEnterHexsides[1]) != null) {
                                if (status.currentHex.getHexsideTerrain(status.targetEnterHexsides[1]).equals(status.currentTerrain)) {
                                    return true;
                                }
                            }
                        }
                        return false;
                    }
                }
            }
        }
        else {
            // have to handle IFW here because can't call getAdjacentHex from within isBlindHex
            // deal with rooftop los across IFW DR
            boolean sourcehexsidetest= status.currentHex.equals(getAdjacentHex(status.sourceHex, status.sourceExitHexsides[0]));
            boolean targethexsidetest= status.currentHex.equals(getAdjacentHex(status.targetHex, status.targetEnterHexsides[0]));
            if(status.source.getTerrain().isRooftop()  && (status.rangeToSource==0 || (status.rangeToSource==1 && sourcehexsidetest ))) {
                return false;
            }
            else if(status.target.getTerrain().isRooftop() && (status.rangeToTarget==0 || (status.rangeToTarget==1 && targethexsidetest))) {
                return false;
            }
            //same height as source/target, but other is higher
            else if((status.groundLevel + status.currentTerrainHgt < Math.max(status.sourceElevation + sourceadj, status.targetElevation + targetadj) &&
                    status.groundLevel + status.currentTerrainHgt == Math.min(status.sourceElevation + sourceadj, status.targetElevation + targetadj))
            ){
                return false;
            }
            // moved code below from checkHexsideTerrainRule to keep all rowhouse/IF walls in one method
            else if (  //now deal with all non-special situations
                //higher than both source/target
                    (status.groundLevel + status.currentTerrainHgt > status.sourceElevation + sourceadj &&
                            status.groundLevel + status.currentTerrainHgt > status.targetElevation + targetadj) ||
                            //same height as both source/target, but 1/2 level
                            (status.groundLevel + status.currentTerrainHgt == status.sourceElevation + sourceadj &&
                                    status.groundLevel + status.currentTerrainHgt == status.targetElevation + targetadj &&
                                    !(status.source.getTerrain().isRooftop() && status.target.getTerrain().isRooftop()) &&
                                    status.currentTerrain.isHalfLevelHeight()) ||
                            //same height as higher source/target, but other is lower
                            (status.groundLevel + status.currentTerrainHgt == Math.max(status.sourceElevation + sourceadj, status.targetElevation + targetadj) &&
                                    status.groundLevel + status.currentTerrainHgt > Math.min(status.sourceElevation + sourceadj, status.targetElevation + targetadj))
                    ) {
                return true;
            }
            // otherwise check for blind hexes
            else {
                if (status.sourceElevation > status.targetElevation) {
                    int testhexside = status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow));
                    Hex testhex = getAdjacentHex(status.currentHex, testhexside);
                        int testrange = range(status.sourceHex, testhex, getMapConfiguration());
                    int oldrange = status.rangeToSource;
                    if (status.rangeToSource > testrange) {
                        status.rangeToSource = testrange;
                    }
                    if (isBlindHex(status, status.currentTerrainHgt)) {
                        status.rangeToSource = oldrange;
                        return true;
                    } else {
                        status.rangeToSource = oldrange;
                    }
                } else if (status.targetElevation > status.sourceElevation) {
                    int testhexside = status.currentHex.getLocationHexside(status.currentHex.getNearestLocation(status.currentCol, status.currentRow));
                    Hex testhex = getAdjacentHex(status.currentHex, testhexside);
                        int testrange = range(status.sourceHex, testhex, getMapConfiguration());
                    int oldrange = status.rangeToTarget;
                    if (status.rangeToTarget > testrange) {
                        status.rangeToTarget = testrange;
                    }
                    if (isBlindHex(status, status.currentTerrainHgt)) {
                        status.rangeToTarget = oldrange;
                        return true;
                    } else {
                        status.rangeToTarget = oldrange;
                    }

                }
            }
        }
        // LOS is not blocked
        return false;
    }
    // if there is a Breach counter on the hexside does it enable los given source/target hexes
    public boolean checkBreachApplies(LOSStatus status, LOSResult result, Location l) {
        if(status.LOSis60Degree || status.LOSisHorizontal) {return false;} // no los possible when along hexside
        if (isAdjacentHexside(status.sourceHex, l) && isAdjacentHexside(status.targetHex, l)) {
            return true;
        }
        else if (l.getTerrain().getName().contains("Interior Factory Wall")){
            return true;
        }
        return false;
    }

    // added by DR to determine hexside when LOS is along hexside
    public int getHexsideWhenLOSAlongHexside( LOSStatus status){
        // code added by DR to return hexside being transversed by LOS in currentHex when LOS is along a hexside
        if (status.targetEnterHexsides[0]==-1) {
            status.targetEnterHexsides[0]= findMissingTargetEnterHexside(0, status);
        }
        if (status.targetEnterHexsides[1]==-1) {
            status.targetEnterHexsides[1]= findMissingTargetEnterHexside(1, status);
        }
        if((status.targetEnterHexsides[0] == 3 && status.targetEnterHexsides[1] == 4)|| (status.targetEnterHexsides[0] == 4 && status.targetEnterHexsides[1] == 3) ){
            return status.currentHex.getNearestHexside(status.currentCol, status.currentRow, 2, 5);
        } else if((status.targetEnterHexsides[0] == 4 && status.targetEnterHexsides[1] == 5)|| (status.targetEnterHexsides[0] == 5 && status.targetEnterHexsides[1] == 4) ){
            return status.currentHex.getNearestHexside(status.currentCol, status.currentRow, 3, 0);
        } else if((status.targetEnterHexsides[0] == 5 && status.targetEnterHexsides[1] == 0)|| (status.targetEnterHexsides[0] == 0 && status.targetEnterHexsides[1] == 5) ){
            return status.currentHex.getNearestHexside(status.currentCol, status.currentRow, 4, 1);
        } else if((status.targetEnterHexsides[0] == 0 && status.targetEnterHexsides[1] == 1)|| (status.targetEnterHexsides[0] == 1 && status.targetEnterHexsides[1] == 0) ){
            return status.currentHex.getNearestHexside(status.currentCol, status.currentRow, 5, 2);
        } else if((status.targetEnterHexsides[0] == 1 && status.targetEnterHexsides[1] == 2)|| (status.targetEnterHexsides[0] == 2 && status.targetEnterHexsides[1] == 1) ){
            return status.currentHex.getNearestHexside(status.currentCol, status.currentRow, 0, 3);
        } else if((status.targetEnterHexsides[0] == 2 && status.targetEnterHexsides[1] == 3)|| (status.targetEnterHexsides[0] == 3 && status.targetEnterHexsides[1] == 2) ){
            return status.currentHex.getNearestHexside(status.currentCol, status.currentRow, 1, 4);
        } else {
            return -1;
        }

    }

    private int findMissingTargetEnterHexside(int missingside, LOSStatus status) {
        // code added by DR to find TargetEnterHexside when one of pair is missing
        int matchside;
        int findside;
        if (missingside==0){
            matchside =status.sourceExitHexsides[1] +3;
            if (matchside>5) {matchside=matchside-6;}
            if (matchside==status.targetEnterHexsides[1]) {
                findside=status.sourceExitHexsides[0]+3;
                if (findside>5) {findside = findside-6;}
                return findside;
            } else {
                return matchside;
            }
        } else {
            matchside =status.sourceExitHexsides[0] +3;
            if (matchside>5) {matchside=matchside-6;}
            if (matchside==status.targetEnterHexsides[0]) {
                findside = status.sourceExitHexsides[1] + 3;
                if (findside > 5) {
                    findside = findside - 6;
                }
                return findside;
            } else {
                return matchside;
            }
        }
        //return -1;
    }
    //method added by DR in support of cropping / flipping to all columns
    public String getMapConfiguration() {
        //this works for one board geo maps only
        return this.cropconfiguration;

        //ToDo fix for all maptypes
        /*if (cropconfiguration.contains("ROadjustment")){return "NormalROadjustment";}
        if (cropconfiguration.contains("Normal") || cropconfiguration.equals("FullHexLeftHalf")) {
            return "Normal";
        } else if(cropconfiguration.contains("EqualRowCount")) {
            if(cropconfiguration.contains("FullHex")) {
                return "FullHexEqualRowCount";
            }
            else {
                return "TopleftHalfHeightEqualRowCount";
            }
        } else if (cropconfiguration.contains("TopleftHalfHeight")) {
            return "TopleftHalfHeight";
        }
        else if (cropconfiguration.equals("FullHex")  || cropconfiguration.equals("FullHexRightHalf")) {
            return "FullHex";
        }
        else if (cropconfiguration.contains("FullHex") && cropconfiguration.contains("HalfHeight")) {
            return "FullHexHalfHeight";
        }
        if (this.flipconfiguration.equals("FulltoHalfHeight")){
            return "TopleftHalfHeight";
        }
        return "Normal";*/
    }
}


