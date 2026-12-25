namespace EOC.Finance.API.DTOs
{
    public class UserDto
    {
        public long Id { get; set; }
        public string Name { get; set; } = string.Empty;
        public string Email { get; set; } = string.Empty;
        public string? Phone { get; set; }
        public string? Address { get; set; }
        public string? MemberCode { get; set; }
        public string VerificationStatus { get; set; } = "APPROVED";
        public bool IsActive { get; set; }
        public long RoleId { get; set; }
        public string RoleName { get; set; } = string.Empty;
        public long? OrganizationId { get; set; }
        public string? OrganizationName { get; set; }
        public string? OrganizationType { get; set; }
        public long? ChurchId { get; set; }
        public string? ChurchName { get; set; }
        public long? DioceseId { get; set; }
        public string? DioceseName { get; set; }
        public long? IntermediateUnitId { get; set; }
        public long? DepartmentId { get; set; }
        public List<string> Permissions { get; set; } = new();
    }
}
