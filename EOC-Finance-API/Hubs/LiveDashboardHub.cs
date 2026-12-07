using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.SignalR;
using System.Security.Claims;
using System.Threading.Tasks;

namespace EOC.Finance.API.Hubs
{
    [Authorize]
    public class LiveDashboardHub : Hub
    {
        // Clients connect to this Hub to receive live national financial updates.
        
        public async Task JoinDioceseGroup(string dioceseId)
        {
            var userRole = Context.User?.FindFirst(ClaimTypes.Role)?.Value;
            var userDiocese = Context.User?.FindFirst("DioceseId")?.Value;

            // Synod Admin can view any diocese, Diocese Admin can view their own diocese
            if (userRole == "SYNOD_ADMIN" || (userRole == "DIOCESE_ADMIN" && userDiocese == dioceseId))
            {
                await Groups.AddToGroupAsync(Context.ConnectionId, $"Diocese_{dioceseId}");
            }
            else
            {
                throw new HubException("Unauthorized to join this diocese real-time stream.");
            }
        }

        public async Task JoinNationalGroup()
        {
            var userRole = Context.User?.FindFirst(ClaimTypes.Role)?.Value;
            if (userRole == "SYNOD_ADMIN")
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
