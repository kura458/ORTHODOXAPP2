using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using EOC.Finance.API.Data;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Controllers
{
    [Authorize]
    [ApiController]
    [Route("api/[controller]")]
    [Route("api/v1/[controller]")]
    public class OrganizationController : ControllerBase
    {
        private readonly AppDbContext _context;

        public OrganizationController(AppDbContext context)
        {
            _context = context;
        }

        [HttpGet("churches")]
        public async Task<IActionResult> GetChurches()
        {
            var churches = await _context.Churches.ToListAsync();
            return Ok(churches);
        }

        [HttpGet("dioceses")]
        public async Task<IActionResult> GetDioceses()
        {
            var dioceses = await _context.Dioceses.ToListAsync();
            return Ok(dioceses);
        }
    }
}
