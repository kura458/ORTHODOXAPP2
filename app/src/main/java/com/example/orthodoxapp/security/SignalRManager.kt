package com.example.orthodoxapp.security

import android.util.Log
import com.example.orthodoxapp.data.network.NetworkClient
import com.microsoft.signalr.Action1
import com.microsoft.signalr.HubConnection
import com.microsoft.signalr.HubConnectionBuilder
import com.microsoft.signalr.HubConnectionState
import io.reactivex.rxjava3.core.Single
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object SignalRManager {
    private const val TAG = "SignalRManager"
    private var hubConnection: HubConnection? = null
    private val _realTimeEvents = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val realTimeEvents = _realTimeEvents.asSharedFlow()

    fun connect(accessToken: String, churchId: Long?, dioceseId: Long?) {
        if (hubConnection?.connectionState == HubConnectionState.CONNECTED) return

        val hubUrl = NetworkClient.getSignalRHubUrl()
        hubConnection = HubConnectionBuilder.create(hubUrl)
            .withAccessTokenProvider(Single.just(accessToken))
            .build()

        hubConnection?.on("ReceiveLiveUpdate", Action1 { message: String ->
            Log.d(TAG, "Live Update: $message")
            _realTimeEvents.tryEmit("REFRESH_INCOME|$message")
        }, String::class.java)

        hubConnection?.on("ReceiveHighValueAlert", Action1 { alert: String ->
            Log.d(TAG, "High Value Alert: $alert")
            _realTimeEvents.tryEmit("NEW_NOTIFICATION|High Value Alert|$alert")
        }, String::class.java)

        hubConnection?.start()?.blockingAwait()
        when {
            churchId != null -> hubConnection?.send("JoinChurchGroup", churchId.toString())
            dioceseId != null -> hubConnection?.send("JoinDioceseGroup", dioceseId.toString())
            else -> hubConnection?.send("JoinNationalGroup")
        }

        Log.d(TAG, "SignalR Connected to $hubUrl and Groups Joined")
    }

    fun disconnect() {
        hubConnection?.stop()?.blockingAwait()
        hubConnection = null
        Log.d(TAG, "SignalR Disconnected")
    }
}
