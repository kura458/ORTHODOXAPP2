using EOC.Finance.API.Constants;
using EOC.Finance.API.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.SignalR;
using System.Security.Claims;
using System.Threading.Tasks;

namespace EOC.Finance.API.Hubs
{
    [Authorize]
    public class LiveDashboardHub : Hub
    {
        private readonly IChurchScopeService _scopeService;

        public LiveDashboardHub(IChurchScopeService scopeService)
        {
            _scopeService = scopeService;
        }

        public async Task JoinChurchGroup(string churchId)
        {
            if (Context.User == null || !long.TryParse(churchId, out var parsedChurchId) ||
                !await _scopeService.CanReadChurchFinancialsAsync(Context.User, parsedChurchId))
            {
                throw new HubException("Unauthorized to join this church real-time stream.");
            }

            await Groups.AddToGroupAsync(Context.ConnectionId, $"Church_{parsedChurchId}");
        }

        public async Task JoinDioceseGroup(string dioceseId)
        {
            if (Context.User == null || !long.TryParse(dioceseId, out var parsedDioceseId))
            {
                throw new HubException("Unauthorized to join this diocese real-time stream.");
            }

            var scope = _scopeService.GetUserScope(Context.User);
            var allowed = _scopeService.IsPatriarchateStaff(Context.User) ||
                          (scope != null &&
                           scope.Role != AppRoles.Member &&
                           scope.OrganizationType == OrganizationTypes.Diocese &&
                           scope.DioceseId == parsedDioceseId);

            if (allowed)
            {
                await Groups.AddToGroupAsync(Context.ConnectionId, $"Diocese_{parsedDioceseId}");
            }
            else
            {
                throw new HubException("Unauthorized to join this diocese real-time stream.");
            }
        }

        public async Task JoinNationalGroup()
        {
            if (Context.User != null && _scopeService.IsPatriarchateStaff(Context.User))
            {
                await Groups.AddToGroupAsync(Context.ConnectionId, "National_Synod");
            }
            else
            {
                throw new HubException("Unauthorized to join national live stream.");
            }
        }
    }

    public interface ILiveDashboardService
    {
        Task BroadcastLiveIncomeAsync(long dioceseId, string churchName, decimal amount);
        Task BroadcastLargeTransactionAlertAsync(string churchName, decimal amount, string category);
    }

    public class LiveDashboardService : ILiveDashboardService
    {
        private readonly IHubContext<LiveDashboardHub> _hubContext;

        public LiveDashboardService(IHubContext<LiveDashboardHub> hubContext)
        {
            _hubContext = hubContext;
        }

        public async Task BroadcastLiveIncomeAsync(long dioceseId, string churchName, decimal amount)
        {
            var message = $"{churchName} just recorded a tithe of {amount} ETB.";
            
            // Broadcast to the specific Diocese
            await _hubContext.Clients.Group($"Diocese_{dioceseId}").SendAsync("ReceiveLiveUpdate", message);
            
            // Broadcast to the Holy Synod global dashboard
            await _hubContext.Clients.Group("National_Synod").SendAsync("ReceiveLiveUpdate", message);
        }

        public async Task BroadcastLargeTransactionAlertAsync(string churchName, decimal amount, string category)
        {
            // If a transaction is massive (e.g., building fund withdrawal > 500,000 ETB), sound the alarm to the Synod
            if (amount >= 500000)
            {
                var alert = $"🚨 CRITICAL ALERT: Large {category} transaction of {amount} ETB recorded at {churchName}.";
                await _hubContext.Clients.Group("National_Synod").SendAsync("ReceiveHighValueAlert", alert);
            }
        }
    }
}
