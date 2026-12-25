using System.ComponentModel.DataAnnotations;
using System.ComponentModel.DataAnnotations.Schema;

namespace EOC.Finance.API.Models;

/// <summary>
/// Unified 4-level EOTC organizational hierarchy entity (SRS Sec 2.2):
/// 1. PATRIARCHATE -> 2. DIOCESE -> 3. WOREDA -> 4. LOCAL_CHURCH.
/// ChurchDepartments remain internal to a LOCAL_CHURCH and are NOT a 5th hierarchy level.
/// </summary>
public class Organization
{
    [Key]
    public long Id { get; set; }

    [Required]
    [MaxLength(200)]
    public string Name { get; set; } = string.Empty;

    [Required]
    [MaxLength(30)]
    public string OrganizationType { get; set; } = Constants.OrganizationTypes.LocalChurch;

    public long? ParentOrganizationId { get; set; }

    [ForeignKey(nameof(ParentOrganizationId))]
    public Organization? ParentOrganization { get; set; }

    public ICollection<Organization> Children { get; set; } = new List<Organization>();

    [MaxLength(250)]
    public string? Location { get; set; }

    [MaxLength(250)]
    public string? ContactInformation { get; set; }

    [MaxLength(200)]
    public string? LeaderName { get; set; }

    [Required]
    [MaxLength(20)]
    public string Status { get; set; } = "ACTIVE";

    public DateTime CreatedDate { get; set; } = DateTime.UtcNow;

    public long? CreatedBy { get; set; }

    /// <summary>
    /// Optional bridge IDs to legacy Diocese / IntermediateUnit / Church tables for non-destructive migration.
    /// </summary>
    public long? LegacyDioceseId { get; set; }
    public long? LegacyIntermediateUnitId { get; set; }
    public long? LegacyChurchId { get; set; }
}
