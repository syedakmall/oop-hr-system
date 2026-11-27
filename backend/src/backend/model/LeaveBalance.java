package backend.model;

import backend.util.JsonUtil;

/**
 * Leave summary for one employee for one calendar year.
 * Only annual leave is limited by the entitlement.
 */
public class LeaveBalance {

    private final int year;
    private final int entitlement;
    private final int annualUsed;
    private final int medicalUsed;
    private final int emergencyUsed;

    public LeaveBalance(int year, int entitlement, int annualUsed, int medicalUsed, int emergencyUsed) {
        this.year = year;
        this.entitlement = entitlement;
        this.annualUsed = annualUsed;
        this.medicalUsed = medicalUsed;
        this.emergencyUsed = emergencyUsed;
    }

    public int getRemaining() { return entitlement - annualUsed; }
    public int getEntitlement() { return entitlement; }
    public int getAnnualUsed() { return annualUsed; }
    public int getMedicalUsed() { return medicalUsed; }
    public int getEmergencyUsed() { return emergencyUsed; }

    public String toJson() {
        return "{" + JsonUtil.pair("year", year) + "," + JsonUtil.pair("entitlement", entitlement) + ","
                + JsonUtil.pair("annualUsed", annualUsed) + "," + JsonUtil.pair("remaining", getRemaining()) + ","
                + JsonUtil.pair("medicalUsed", medicalUsed) + ","
                + JsonUtil.pair("emergencyUsed", emergencyUsed) + "}";
    }
}
