package model;

import java.time.LocalDateTime;

public class Customer extends User {
    public enum CustomerType {
        NORMAL, STUDENT, VIP
    }

    private CustomerType customerType;
    private String studentId;
    private int loyaltyPoints;
    /** VIP membership is paid annually; null means a legacy account with no recorded expiry. */
    private LocalDateTime membershipUntil;

    public Customer(String id, String fullName, String phone, String email, CustomerType customerType) {
        this(id, fullName, phone, email, customerType, null, 0, null);
    }

    public Customer(String id, String fullName, String phone, String email,
                    CustomerType customerType, String studentId) {
        this(id, fullName, phone, email, customerType, studentId, 0, null);
    }

    public Customer(String id, String fullName, String phone, String email,
                    CustomerType customerType, String studentId, int loyaltyPoints) {
        this(id, fullName, phone, email, customerType, studentId, loyaltyPoints, null);
    }

    public Customer(String id, String fullName, String phone, String email,
                    CustomerType customerType, String studentId, int loyaltyPoints,
                    LocalDateTime membershipUntil) {
        super(id, fullName, phone, email);
        this.customerType = customerType;
        this.studentId = studentId;
        this.loyaltyPoints = loyaltyPoints;
        this.membershipUntil = membershipUntil;
    }

    public CustomerType getCustomerType() { return customerType; }
    public void setCustomerType(CustomerType customerType) { this.customerType = customerType; }
    public String getStudentId() { return studentId; }
    public void setStudentId(String studentId) { this.studentId = studentId; }
    public int getLoyaltyPoints() { return loyaltyPoints; }
    public void setLoyaltyPoints(int loyaltyPoints) { this.loyaltyPoints = loyaltyPoints; }
    public LocalDateTime getMembershipUntil() { return membershipUntil; }
    public void setMembershipUntil(LocalDateTime membershipUntil) { this.membershipUntil = membershipUntil; }

    @Override
    public String getRoleInfo() {
        return "Customer (" + customerType + "): " + getFullName();
    }
}
