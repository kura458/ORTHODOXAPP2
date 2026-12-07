# ORTHODOXAPP2 — System Architecture & Layer Diagram

## Overview
ORTHODOXAPP2 (Tewahedo Connect) is designed as a **Hybrid Android + ASP.NET Core Web API Platform**.

```
+-----------------------------------------------------------------------------+
|                            LAYER 1: MOBILE CLIENT                           |
|      Android Application (Kotlin, Jetpack Compose, Material 3, Navigation) |
|   - Synod Dashboard      - Diocese Dashboard     - Church Dashboard         |
|   - Member Portal        - Chure Mutual Aid      - Financial Ledger         |
+-----------------------------------------------------------------------------+
                                      |
                      HTTPS / REST / JWT / SignalR WebSockets
                                      v
+-----------------------------------------------------------------------------+
|                            LAYER 2: CENTRAL BACKEND                         |
|             ASP.NET Core 8 Web API (C#, Entity Framework Core 8)            |
|   - Identity & RBAC      - Organization          - Financial Ledger         |
|   - Chure Payouts        - Approvals             - SignalR Live Hub         |
+-----------------------------------------------------------------------------+
                                      |
                                      v
+-----------------------------------------------------------------------------+
|                          LAYER 3: CENTRAL DATA                              |
|           Microsoft SQL Server (Production Relational Database)              |
+-----------------------------------------------------------------------------+
                                      ^
                                      | (Background WorkManager Sync)
+-----------------------------------------------------------------------------+
|                      LAYER 4: LOCAL ANDROID STORAGE                         |
|                 Android Room SQLite (Offline Persistence Cache)             |
+-----------------------------------------------------------------------------+
```
