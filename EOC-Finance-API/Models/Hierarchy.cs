using System.ComponentModel.DataAnnotations;
using System.ComponentModel.DataAnnotations.Schema;

namespace EOC.Finance.API.Models
{
    public class Diocese
    {
        [Key]
        public long Id { get; set; }

        [Required]
        public string Name { get; set; } = string.Empty;

        public string? BishopName { get; set; }

        public string? Description { get; set; }
    }

    /// <summary>
    /// Level 3 in the five-level ecclesiastical hierarchy:
    /// Holy Synod -> Diocese -> Intermediate Administrative Unit -> Local Church -> Church Department.
    /// </summary>
    public class IntermediateUnit
    {
        [Key]
        public long Id { get; set; }

        [Required]
        public string Name { get; set; } = string.Empty;

        public long DioceseId { get; set; }
        [ForeignKey(nameof(DioceseId))]
        public Diocese? Diocese { get; set; }

        public string? AdministratorName { get; set; }

        public string? Description { get; set; }

        public string Status { get; set; } = "ACTIVE";
    }

    public class Church
    {
        [Key]
        public long Id { get; set; }

        [Required]
        public string Name { get; set; } = string.Empty;

        public string? Location { get; set; }

        public double? Latitude { get; set; }
        public double? Longitude { get; set; }

        public long DioceseId { get; set; }

        public long? IntermediateUnitId { get; set; }
        [ForeignKey(nameof(IntermediateUnitId))]
        public IntermediateUnit? IntermediateUnit { get; set; }

        public string Status { get; set; } = "ACTIVE";
    }

    /// <summary>
    /// Level 5 in the five-level ecclesiastical hierarchy (e.g., Sunday School, Choir, Development).
    /// </summary>
    public class ChurchDepartment
    {
        [Key]
        public long Id { get; set; }

        [Required]
        public string Name { get; set; } = string.Empty;

        public long ChurchId { get; set; }
        [ForeignKey(nameof(ChurchId))]
        public Church? Church { get; set; }

        public string? ManagerName { get; set; }

        public string? Description { get; set; }

        public string Status { get; set; } = "ACTIVE";
    }
}
