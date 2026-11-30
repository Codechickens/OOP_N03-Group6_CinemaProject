package model;

public class Staff extends User {
    public enum StaffRole {
        ADMIN, STAFF
    }

    private StaffRole staffRole;

    public Staff(String id, String fullName, String phone, String email, StaffRole staffRole) {
        super(id, fullName, phone, email);
        this.staffRole = staffRole;
    }

    public StaffRole getStaffRole() { return staffRole; }
    public void setStaffRole(StaffRole staffRole) { this.staffRole = staffRole; }

    @Override
    public String getRoleInfo() {
        return staffRole + ": " + getFullName();
    }
}
