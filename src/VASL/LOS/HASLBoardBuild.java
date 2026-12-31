package VASL.LOS;

import VASL.LOS.Map.ASLPersistElevation;
import VASL.build.module.ASLMap;
import VASL.build.module.map.boardArchive.SharedBoardMetadata;
import VASL.build.module.map.boardPicker.BoardException;
import VASL.build.module.map.boardPicker.VASLBoard;
import VASSAL.build.GameModule;

import javax.swing.*;
import java.awt.*;
import java.util.LinkedList;
import java.awt.geom.Point2D;



// Constructor 2: Takes 2 Strings
public class HASLBoardBuild implements LOSMapBuild {
    private LinkedList<VASLBoard> vaslboards;
    private Rectangle mapBoundary;
    private GameModule mod;
    private VASL.LOS.Map.Map VASLMap;
    private SharedBoardMetadata sharedBoardMetadata = null;

    public HASLBoardBuild(LinkedList<VASLBoard> vaslboards,  Rectangle mapBoundary,  GameModule mod, SharedBoardMetadata sharedBoardMetadata) {
        this.vaslboards = vaslboards;
        this.mapBoundary = mapBoundary;
        this.mod = mod;
        this.sharedBoardMetadata = sharedBoardMetadata;
    }

    /**
     * Builds the VASL map
     * a VASL map is required by the VASL LOS engine; if map does not support VASL LOS checking then no need for VASL Map
     * the VASL map is first created as an empty shell of the correct size in pixels and with a hex grid
     * that has the required number of hexes and also the proper hex configuration along the left and right map edges
     * this grid will always have hex A1 as the top left hex with whatever hex configuration (full/half height and width)
     * is required by cropping
     * after the empty VASL map is created addBoardsToMap is called to populate the VASL map with board data
     *
     * Use this method to initiate LOS for HASL boards that support los checking
     */
    @Override
    public void buildLOSMap() {
        // comes from ASLMap.buildVASLMapforNonStandardBoards(vaslboards, mapBoundary, mod);

        String passcropgridconfig = "Normal"; //default value before cropping/flipping adjustment
        String passboardgridconfig = "Normal"; // default value of grid configuration of geo and a/b boards
        boolean iscropping = false;
        double hexheight = 0.0; //hex height in pixels
        double hexwidth = 0.0;  //hex width in pixels
        String gridconfigWidth = "";
        String fliphexconfig = "";
        int indexOfCol1 = 0;  //numerical index of map columns (A, B, C, . . .) zero-based
        int indexOfCol2 = 0;
        int valueOfRow1 = 0;  //numerical index of map Rows - zero-based
        int valueOfRow2 = 0;
        int mapwidthinhexes =0;
        int mapheightinhexes =0;
        boolean B0istrue = false;

        // remove the edge buffer from the map boundary size
        mapBoundary.width -= vaslboards.get(0).getMap().getEdgeBuffer().getWidth();
        mapBoundary.height -= vaslboards.get(0).getMap().getEdgeBuffer().getHeight();

        // create the VASL map object with the correct size and underlying hex grid configuration
        // variables to pass cropping values
        gridconfigWidth = "A1HalfHexWidth"; //A1 default value before cropping/flipping adjustment
        String toplefthexheight = "A1HexFullHeight"; // holds height of top left hex after crop; start with default value
        String toprighthexheight = "RightHexFullHeight"; // holds height of top right hex after crop; start with default value
        String toplefthexwidth = "A1HalfHexWidth"; // holds with width of the top left hex after crop; start with default value
        String toprighthexwidth = "HalfHexWidth";
        // used in calculating A1 and B1 positions
        int centerX = 0; int centerY = 0; int halfWidth = 0; int halfHeight = 0;
        int previousx = 0; int previousy = 0; double passA1centerx = 0; double passA1centery = 0;

        try {
            for (VASLBoard b : vaslboards) {
                //default values
                indexOfCol1 = 0;
                indexOfCol2 = b.getWidth() - 1;
                valueOfRow1 = 0;
                valueOfRow2 = b.getHeight(); //default value
                toplefthexheight = "A1FullHexHeight"; toplefthexwidth = "A1HalfHexWidth";
                B0istrue = false;

                // perimeter adjustment
                Point2D.Double zerozero = new Point2D.Double(b.getZeroZeroX(), b.getZeroZeroY());

                //use A1, B1 values to determine grid configuration
                //start with base board


                // left edge hex width
                centerX = (int) Math.floor(b.getA1CenterX() - zerozero.getX());
                halfWidth = (int) Math.floor(b.getHexWidth() / 2.0);
                toplefthexwidth = (centerX == 0) ? "A1HalfHexWidth" // eg Dinant
                        : (centerX == halfWidth) ? "A1FullHexWidth" //
                        : (centerX > 0 && centerX < halfWidth) ? "A1HalfHexWidthOffset"  // eg RBv3
                        : (centerX > halfWidth) ? "A1FullHexWidthOffset"  //eg DaE
                        : toplefthexwidth;

                // left edge hex height
                centerY = (int) Math.floor(b.getA1CenterY() - zerozero.getY());
                hexheight = (int)Math.floor(b.getHexHeight());
                halfHeight = (int)Math.floor(b.getHexHeight() / 2.0);
                toplefthexheight = (centerY == 0) ? "A1HalfHexHeight"
                        : (centerY == halfHeight) ? "A1FullHexHeight"
                        : (centerY > 0 && centerY < halfHeight) ? "A1HalfHexHeightOffset"
                        : (centerY > halfHeight) ? "A1FullHexHeightOffset"
                        : (centerY == hexheight) ? "A0HalfHexHeight"
                        : (centerY == hexheight + halfHeight) ? "A0FullHexHeight"
                        : toplefthexheight;

                // second column begins with B0 or B1
                centerY = (int) Math.floor(b.getB1CenterY());  //  - zerozero.getY());
                halfHeight = (int)Math.floor(b.getHexHeight() / 2.0);
                B0istrue =  (centerY == hexheight) ? true
                        : (centerY == hexheight + halfHeight) ? true
                        : (centerY  > hexheight && centerY < (hexheight + halfHeight)) ? true
                        : B0istrue;

                if (b.isCropped()) {
                    //set Width value
                    if (b.nearestFullRow) {  //value set in ASLBoard.getState() or ASLBoard.crop()
                        // if both left and right edges of this board are cropped, cropgridconfig will equal "FullHexWidth"
                        // left edge is cropped to full hex; otherwise default value by bd
                        if (b.getCropBounds().getX() != 0) {
                            gridconfigWidth = "FullHexWidth";
                            toplefthexwidth = "FullHexWidth";
                        }
                        // right edge is cropped to full hex; if not cropped then default value
                        if (b.getCropBounds().getMaxX() != b.getUncroppedSize().getWidth()) {
                            //gridconfigWidth = "FullHexWidth";
                            toprighthexwidth = "FullHexWidth";
                        } else {
                            if (b.getName().contains("RBv3") || b.getName().contains("SaPF")) {
                                //gridconfigWidth = "HalfHexWidthOffset";
                                toprighthexwidth = "HalfHexWidthOffset";
                            } else if (b.getName().contains("RO")) {
                                //gridconfigWidth = "HalfHexWidthOffset";
                                toplefthexheight = "LeftHexHalfHeight";
                                toprighthexwidth = "HalfHexWidthOffset";
                            } else if (b.getName().contains("DaE")) {
                                //gridconfigWidth = "FullHexWidth";
                                toprighthexwidth = "FullHexWidthOffset";
                            } else if (b.getName().contains("SG")) {
                                //gridconfigWidth = "HalfHexWidthOffset";
                                toplefthexheight = "LeftHexFullHeightOffset";
                                toprighthexwidth = "HalfHexWidthOffset";
                            }else if (b.getName().contains("VotG")) {
                                //gridconfigWidth = "FullHexWidth";
                                toprighthexwidth = "FullHexWidthOffset";
                            }
                        }
                    }
                    else if (b.getCropBounds().getX() != 0){  // board is cropped to half hex on left side
                        toplefthexwidth = "HalfHexWidth";

                    } // if not cropped on left side use default value

                    //retrieve crop values
                    /*ASLMap.CropValues cropvalues = new ASLMap.CropValues(b, gridconfigWidth, toplefthexwidth);
                    b.nearestFullRow = cropvalues.nearestFullRow;
                    gridconfigWidth = cropvalues.getgridconfigWidth();
                    toplefthexwidth = cropvalues.gettoplefthexwidth();
                    indexOfCol1 = cropvalues.getindexOfCol1();
                    indexOfCol2 = cropvalues.getindexOfCol2();
                    valueOfRow1 = cropvalues.getvalueOfRow1();
                    valueOfRow2 = cropvalues.getvalueOfRow2();

                    // use crop values to determine left- and right-edge hex height configuration
                    // hexgrid contains zero-based arrays so first col, col[0] (ie A) is always even
                    // cropping height in hexes (via Coord) seems to have no impact
                    boolean Col1isOdd = indexOfCol1 % 2 == 0 ? false : true;
                    boolean Col1isEven = !Col1isOdd;
                    boolean Col2isOdd = indexOfCol2 % 2 == 0 ? false : true;
                    boolean Col2isEven = !Col2isOdd;
                    if (Col1isEven) {
                        toplefthexheight = b.getName().equals("RO") ? "LeftHexHalfHeight" : "LeftHexFullHeight";
                        toplefthexheight = b.getName().equals("SG") ? toplefthexheight + "Offset" : toplefthexheight;  // SG has top border
                    } else if (Col1isOdd) {
                        toplefthexheight = b.getName().equals("RO") ? "LeftHexFullHeight" : "LeftHexHalfHeight";
                        toplefthexheight = b.getName().equals("SG") ? toplefthexheight + "Offset" : toplefthexheight;   // SG has top border
                    }
                    if (Col2isEven) {
                        toprighthexheight = b.getName().equals("RO") ? "RightHexHalfHeight" : "RightHexFullHeight";
                    } else if (Col2isOdd) {
                        toprighthexheight = b.getName().equals("RO") ? "RightHexFullHeight" : "RightHexHalfHeight";
                    }

                    // handle row cropping exceptions explicitly
                    if (b.getName().contains("RO") && valueOfRow1 > 0) {
                        toplefthexheight =  Col1isOdd ? "LeftHexHalfHeight" : "LeftHexFullHeight";
                    }*/
                }
                // No flipping of HASL Boards
                if (b.isReversed()) {
                    JOptionPane.showMessageDialog(null, "Cannot add LOS to a HASL board that is flipped. No update possible at present. Continue without LOS or Re-select Boards with no flipping.",
                            "Cannot Add LOS to this Map . . . ", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                //Leave this code as may try to add support for flipping later
                /*// flip values
                // these values are set/used here and passed to next method (addBoard . . . ) which uses them to flip
                if (b.isReversed()) {
                    // hex width
                    if (b.nearestFullRow) {
                        fliphexconfig = "FullHexWidth";
                        toplefthexwidth = "FullHexWidth";
                    }
                    if (gridconfigWidth.equals("FullHexWidthRightHalf")) {
                        fliphexconfig = "FullHexWidthLeftHalf";
                        toplefthexwidth = "HalfHexWidth";
                    } else if (gridconfigWidth.equals("FullHexWidthLeftHalf")) {
                        fliphexconfig = "FullHexWidthRightHalf";
                        toplefthexwidth = "FullHexWidth";
                    }
                    // hex height
                    toplefthexheight = toprighthexheight.equals("RightHexFullHeight") ? "LeftHexFullHeight" : "LeftHexHalfHeight";
                    fliphexconfig += toplefthexheight;;
                }*/

                // set crop variables
                int boardwidthinhexes = indexOfCol2 - indexOfCol1 + 1;
                mapheightinhexes = (int) Math.round(mapBoundary.height / b.getHexHeight());
                if (!(vaslboards.get(0) == null) && b.equals(vaslboards.get(0))) {  // error handling issue#2012
                    if (toplefthexwidth.contains("A1HalfHexWidthOffset") || toplefthexwidth.contains("A1FullHexWidthOffset")) {
                        passA1centerx = b.getA1CenterX(); // board is not cropped on left edge and A1centerx will include offset
                    }
                    //else if ((b.getVASLBoardArchive().getBoardName().contains("DaE") || b.getVASLBoardArchive().getBoardName().contains("VotG")) && toplefthexwidth.contains("FullHexWidthOffset")) {
                    //    passA1centerx = b.getA1CenterX();
                    //}
                    else if (toplefthexwidth.contains("A1FullHexWidth")) {
                        passA1centerx = b.getHexWidth() / 2;  // board is cropped to a full hex on left side, ignore offset
                    }
                    else if (toplefthexwidth.contains("A1HalfHexWidth")) {
                        passA1centerx = 0;  // board is cropped to a half hex on left side; ignore offset
                    }

                }
                if ((!(vaslboards.get(0) == null)) && b.equals(vaslboards.get(0))) {  // error handling issue#2012
                    if (toplefthexheight.contains("Offset")) {
                        passA1centery = toplefthexheight.contains("HalfHeight") ? (b.getA1CenterY() - b.getHexHeight() /2) : b.getA1CenterY();
                    } else {
                        passA1centery = toplefthexheight.equals("A1FullHexHeight") ? b.getHexHeight() / 2 : 0;
                    }
                }

                // update map values
                if (b.bounds().getX() > previousx) {
                    mapwidthinhexes += previousx == 0 ? boardwidthinhexes : boardwidthinhexes - 1;
                    previousx += b.bounds().getX();
                }
            }
            // create the map for either a single or multi-board map; missing values just the shell
            boolean haslnongeo = true;
            VASLMap = new VASL.LOS.Map.Map(vaslboards, passA1centerx, passA1centery, sharedBoardMetadata.getTerrainTypes(), mapwidthinhexes, mapheightinhexes, mapBoundary, haslnongeo);
            addHASLBoardsToMap(vaslboards, mod, fliphexconfig);
            if (VASLMap != null) {
                mod.warn("VASL LOS Enabled");
            }
        }
        // clean up and fall back to legacy mode if an unexpected exception is thrown
        catch (Exception e) {
            //setLegacyMode();
            //logError(e.toString());
            mod.getChatter().send(e.toString());
        }
    }

    protected void addHASLBoardsToMap(LinkedList<VASLBoard> vaslboards, GameModule mod, String fliphexconfig) throws BoardException {
        for (VASLBoard board : vaslboards) {
            addOneHASLBoardToMap(board, mod, fliphexconfig);
        }
        // ToDo test this method is working properly - especially for hexsides (Bocage!)
        // does it need to be done here?
        VASLMap.resetHexTerrain();

    }
    protected void addOneHASLBoardToMap(VASLBoard board, GameModule mod, String fliphexconfig) throws BoardException {
        // add the board to the VASL map
        try {
            // Add the LOS data to the map - cropped if necessary
                ASLPersistElevation aslpe = new ASLPersistElevation();
                boolean persistelevation = aslpe.setpersistelevprop(true);
                VASL.LOS.Map.Map newvaslmap = board.getVASLBoardArchive().addHASLLOSDatatoVASLMap(sharedBoardMetadata.getTerrainTypes(), board, VASLMap, fliphexconfig, persistelevation);
                VASLMap = newvaslmap;

        } catch (BoardException e) {
            //setLegacyMode();
            mod.getChatter().send("VASL LOS Disabled. Safe to continue to play: VASSAL los active");
        } catch (Exception e) {
            //setLegacyMode();
            //logException(e);
            mod.getChatter().send("VASL LOS disabled due to Board issue. Safe to continue to play. VASSAL los active");
        } finally {

        }
    }
    public VASL.LOS.Map.Map getVASLMap() {
        return VASLMap;
    }
}

