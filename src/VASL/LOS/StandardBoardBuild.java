package VASL.LOS;

// Constructor 1: Takes 1 String
public class StandardBoardBuild implements LOSMapBuild {

    String phoneNumber;
    private VASL.LOS.Map.Map VASLMap;
    public StandardBoardBuild(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    @Override
    public void buildLOSMap() {
        System.out.println("Sending SMS to " + phoneNumber);
    }

    public VASL.LOS.Map.Map getVASLMap() {
        return null;
    }
}
