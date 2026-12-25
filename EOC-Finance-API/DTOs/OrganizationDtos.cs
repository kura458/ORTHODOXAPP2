namespace EOC.Finance.API.DTOs
{
    public class DioceseDto
    {
        public long Id { get; set; }
        public string Name { get; set; } = string.Empty;
        public string? BishopName { get; set; }
        public string? Description { get; set; }
    }

    public class ChurchDto
    {
        public long Id { get; set; }
        public string Name { get; set; } = string.Empty;
        public string? Location { get; set; }
        public double? Latitude { get; set; }
        public double? Longitude { get; set; }
        public long DioceseId { get; set; }
        public long? IntermediateUnitId { get; set; }
        public string? DioceseName { get; set; }
        public string Status { get; set; } = "ACTIVE";
    }

    public class OrganizationDto
    {
        public long Id { get; set; }
        public string Name { get; set; } = string.Empty;
        public string OrganizationType { get; set; } = "LOCAL_CHURCH";
        public long? ParentOrganizationId { get; set; }
        public string? ParentOrganizationName { get; set; }
        public string? Location { get; set; }
        public string? ContactInformation { get; set; }
        public string? LeaderName { get; set; }
        public string Status { get; set; } = "ACTIVE";
        public DateTime CreatedDate { get; set; }
        public long? CreatedBy { get; set; }
        public long? LegacyDioceseId { get; set; }
        public long? LegacyIntermediateUnitId { get; set; }
        public long? LegacyChurchId { get; set; }
    }

    public class CreateOrganizationDto
    {
        public string Name { get; set; } = string.Empty;
        public string OrganizationType { get; set; } = "LOCAL_CHURCH";
        public long? ParentOrganizationId { get; set; }
        public string? Location { get; set; }
        public string? ContactInformation { get; set; }
        public string? LeaderName { get; set; }
        public string Status { get; set; } = "ACTIVE";
    }

    public class ChurchDepartmentDto
    {
        public long Id { get; set; }
        public string Name { get; set; } = string.Empty;
        public long ChurchId { get; set; }
        public string? ManagerName { get; set; }
        public string? Description { get; set; }
        public string Status { get; set; } = "ACTIVE";
    }
}
