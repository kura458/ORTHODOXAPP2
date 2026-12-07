# GROUP 4 PROJECT PROPOSAL

## **Improvement of the Ethiopian Orthodox Tewahedo Church Financial Management System (ORTHODOXAPP2)**

---

### **Executive Summary**
This project proposal presents a comprehensive modernization plan for the **Ethiopian Orthodox Tewahedo Church Financial Management System (ORTHODOXAPP2)**. The Ethiopian Orthodox Tewahedo Church (EOTC) is one of the oldest Christian institutions in the world, managing an extensive network of Holy Synods, Dioceses, Monasteries, Parishes, and Millions of Faithful Members globally. 

The **ORTHODOXAPP2** platform (also known as *Tewahedo Connect*) bridges ancient ecclesiastical governance with modern software engineering. It delivers a secure, multi-tier, offline-first enterprise solution consisting of a modern **Android application built with Jetpack Compose** and a robust **.NET 8 Web API backend supported by Microsoft SQL Server**.

---

## **1. Introduction and Background**

### **1.1 Institutional Context**
The Ethiopian Orthodox Tewahedo Church (EOTC) operates under a deeply structured, historical hierarchy:
1. **Holy Synod (ቅዱስ ሲኖዶስ)**: The supreme administrative and spiritual body overseeing all domestic and international dioceses.
2. **Diocese / Eparchy (ሀገረ ስብከት)**: Episcopal jurisdictions led by Archbishops/Bishops overseeing local church districts.
3. **Parish / Local Church (ቤተ ክርስቲያን)**: The community level, managed by parish administrators, priests, and treasurers.
4. **Faithful Members (ምዕመናን)**: The church community contributing Tithes (*Asrat*), offerings, special pledges, and participating in traditional mutual aid groups (*Chure*).

### **1.2 Financial Complexity**
The financial ecosystem of the EOTC is complex and multi-faceted:
- **Diverse Revenue Streams**: Regular Tithe contributions (*10% Asrat*), general donations, vows (*Silet*), sanctuary project funds, and international diaspora remittances.
- **Traditional Financial Practices**: Local parish traditional mutual aid and rotating credit groups known as **Chure** (or *Equb*).
- **Hierarchical Remittances**: Parishes must forward specified administrative percentages to Dioceses, which in turn remit central funds to the Holy Synod for national and international development, education, and social programs.
- **Multi-Currency Operations**: Contributions originate in Ethiopian Birr (ETB) as well as USD, EUR, GBP, CAD, and AED from overseas dioceses.

---

## **2. Proposed System Improvements & Technical Architecture**

### **2.1 High-Level Architecture**

```
+-------------------------------------------------------------------------+
|                         PRESENTATION LAYER                              |
|   Android App (Jetpack Compose, Material 3, ViewModel, StateFlow)       |
+-------------------------------------------------------------------------+
                                    |
                                    v
+-------------------------------------------------------------------------+
|                         DATA & SYNC LAYER                               |
|   Room SQLite Local DB <---> Sync Manager Queue <---> Network Client    |
+-------------------------------------------------------------------------+
                                    |  (HTTPS / REST / WebSockets SignalR)
                                    v
+-------------------------------------------------------------------------+
|                         BACKEND SERVICE LAYER                           |
|   ASP.NET Core 8 Web API (17 Ecclesiastical Services + Controllers)     |
+-------------------------------------------------------------------------+
                                    |
                                    v
+-------------------------------------------------------------------------+
|                         PERSISTENCE LAYER                               |
|   Microsoft SQL Server (Entity Framework Core 8, Relational Model)      |
+-------------------------------------------------------------------------+
```

---

## **3. Key Modules & System Capabilities**

| Module | Purpose & Functionality |
| :--- | :--- |
| **Ecclesiastical RBAC** | Strict hierarchical access segmentation (`SYNOD_ADMIN`, `DIOCESE_ADMIN`, `CHURCH_ADMIN`, `MEMBER`). |
| **Income & Expense Tracking** | Digital entry of Tithes, General Donations, and Vows with payment methods. |
| **Digitized *Chure* Group System** | Full digital management of church mutual aid funds, tracking member contributions, rotation schedules, and payouts. |
| **Offline Sync & Conflict Engine** | Local persistence via Room database with background queueing (`SyncQueue`). |
| **Multi-Currency & Live Rates** | Real-time exchange rate conversion fetching rates for USD, EUR, GBP, CAD, AED into ETB. |
| **Audit Logging & Security** | Granular audit trail capturing `userId`, `action`, `tableName`, `oldValue`, `newValue`, and `timestamp`. |
| **Multilingual Localization** | Native text string switching supporting 15 Ethiopian languages. |

---
*Submitted by **Group 4** — Modernizing Ecclesiastical Management with Faith, Integrity, and Technology.*
