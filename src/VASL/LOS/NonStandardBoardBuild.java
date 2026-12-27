package VASL.LOS;

import VASL.build.module.map.boardPicker.VASLBoard;
import VASSAL.build.GameModule;

import java.awt.*;
import java.util.LinkedList;

// Constructor 3: Takes 1 int
public class NonStandardBoardBuild implements LOSMapBuild {

        LinkedList<VASLBoard> vaslboards;
        Rectangle mapBoundary;
        GameModule mod;
        private VASL.LOS.Map.Map VASLMap;

        public NonStandardBoardBuild(LinkedList<VASLBoard> vaslboards,  Rectangle mapBoundary) {
                this.vaslboards = vaslboards;
                this.mapBoundary = mapBoundary;

        }

        @Override
        public void buildLOSMap() {
                //System.out.println("Sending SMS to " + (phoneNumber));
        }

        public VASL.LOS.Map.Map getVASLMap() {
            return VASLMap;
        }

}
