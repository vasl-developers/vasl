package VASL.LOS;

import VASL.build.module.map.boardArchive.SharedBoardMetadata;
import VASL.build.module.map.boardPicker.VASLBoard;
import VASSAL.build.GameModule;

import java.awt.*;
import java.util.LinkedList;

public class LOSMapFactory {

    // Creates GEO, Double-Sided, Deluxe maps
    public static LOSMapBuild createLOSMapBuild(String phoneNumber) {
        return new StandardBoardBuild(phoneNumber);
    }

    // Creates HASL maps
    public static LOSMapBuild createLOSMapBuild(LinkedList<VASLBoard> vaslboards, Rectangle mapBoundary, GameModule mod, SharedBoardMetadata sharedBoardMetadata) {
        return new HASLBoardBuild(vaslboards,  mapBoundary,  mod, sharedBoardMetadata);
    }

    // Creates NonStandard maps
    public static LOSMapBuild createLOSMapBuild(LinkedList<VASLBoard> vaslboards, Rectangle mapBoundary) {
        return new NonStandardBoardBuild(vaslboards, mapBoundary);
    }
}
