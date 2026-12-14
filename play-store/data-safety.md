# Data safety form – answers for GPS Stamp Camera

Play Console → **Policy and programs → App content → Data safety**. These answers match what the code does in
version 1.2.2. Re-check them if you add features (analytics, ads, accounts, cloud backup…).

## Overview

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | **Yes** (location is sent to map, weather and address services) |
| Is all of the user data collected by your app encrypted in transit? | **Yes** (all requests use HTTPS) |
| Do you provide a way for users to request that their data is deleted? | **No**. You don't store any user data, so there is nothing to delete. Play lets you answer No; if asked, explain that no data leaves the device except map, weather and address requests, which the app does not store |
| Account creation | The app has no accounts and no login |

## Data types

Tick **only** these:

### Location → Approximate location ✅ and Precise location ✅

| Question | Answer |
|---|---|
| Collected or shared? | **Collected** (sent off the device to fetch the map, weather and address) |
| Shared? | **No**. The map, weather and geocoding services only provide functionality to the app (Play counts these as service providers, which is not "sharing") |
| Is this data processed ephemerally? | **No**. Answer No to be safe: the app doesn't keep it, but you can't guarantee the third-party services don't log requests |
| Is collection required or optional? | **Optional**. Users can deny location, or turn the map and weather off, and still use the camera |
| Why is this data collected? | **App functionality** only |

### Do NOT tick

| Data type | Why not |
|---|---|
| Photos and videos | Saved on the device only. Sharing happens only when the user taps Share, which is user-initiated and not "collection" |
| Audio (voice or sound recordings) | Video sound is recorded to a file on the device only |
| Files and docs, Contacts, Calendar, Messages | Not accessed |
| Personal info (name, email, user IDs…) | No accounts |
| App activity, App info and performance, Crash logs, Diagnostics | No analytics or crash reporting SDKs |
| Device or other IDs | Not read |
| Financial info, Health and fitness, Web browsing | Not accessed |

## Security practices summary shown to users
- Data is encrypted in transit
- You can't request data deletion (there is no stored data)
