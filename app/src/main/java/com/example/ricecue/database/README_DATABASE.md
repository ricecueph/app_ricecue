# Disease Scan Database System

## Overview
This database system stores complete information about rice disease scans, including farmer details, disease information, treatment, location, date, and images.

## Database Structure

### ScanRecord Entity
Stores all information about a disease scan:

| Field | Type | Description |
|-------|------|-------------|
| `id` | int | Primary key (auto-generated) |
| `farmerName` | String | Full name of the farmer |
| `farmerId` | String | Firebase user ID or Farmer's ID number |
| `mobileNumber` | String | Farmer's mobile number |
| `diseaseName` | String | Detected disease name |
| `severity` | String | Disease severity (Mild, Moderate, Severe) |
| `treatment` | String | Recommended treatment |
| `location` | String | Paddy location (Paddy 1, Paddy 2, etc.) |
| `barangay` | String | Barangay name |
| `municipality` | String | Municipality name |
| `province` | String | Province name |
| `fullAddress` | String | Complete address |
| `dateScanned` | long | Timestamp when scanned |
| `accuracy` | int | Confidence level percentage |
| `treesCount` | String | Number of affected trees |
| `localImagePath` | String | Local storage path for image |
| `firebaseImageUrl` | String | Firebase Storage URL for image |
| `syncedToFirestore` | boolean | Whether synced to cloud |
| `imagePendingUpload` | boolean | Whether image upload is pending |
| `status` | String | Treatment status (pending, treated, archive) |
| `historyIndex` | int | Reference to history index |

## How to Use

### 1. Save a Scan Record

```java
// Create a scan record
ScanRecord scanRecord = new ScanRecord();
scanRecord.diseaseName = "Sheath Blight";
scanRecord.severity = "Moderate";
scanRecord.treatment = "Copper-Based Fungicide";
scanRecord.location = "Paddy 1";
scanRecord.dateScanned = System.currentTimeMillis();
scanRecord.confidenceLevel = 95;
scanRecord.treesCount = "25";
scanRecord.status = "pending";
scanRecord.historyIndex = 1;

// Save to database (includes image)
ScanRecordManager manager = ScanRecordManager.getInstance(context);
manager.saveScanRecord(scanRecord, imageBitmap, new ScanRecordManager.SaveCallback() {
    @Override
    public void onSuccess(ScanRecord record) {
        // Scan record saved successfully
        Log.d(TAG, "Record saved with ID: " + record.id);
    }

    @Override
    public void onError(String error) {
        // Handle error
        Log.e(TAG, "Error: " + error);
    }
});
```

### 2. Retrieve Scan Records

```java
ScanRecordManager manager = ScanRecordManager.getInstance(context);

// Get all scans
manager.getAllScans(records -> {
    for (ScanRecord record : records) {
        Log.d(TAG, "Disease: " + record.diseaseName);
    }
});

// Get scans by farmer
manager.getScansByFarmer(farmerId, records -> {
    // Process farmer's scans
});

// Get specific scan by history index
manager.getScanByHistoryIndex(1, record -> {
    if (record != null) {
        // Use the record
    }
});
```

### 3. Update Status

```java
// Get the record
manager.getScanByHistoryIndex(historyIndex, record -> {
    if (record != null) {
        // Update status to treated
        record.status = "treated";
        record.updatedAt = System.currentTimeMillis();
        
        // Save changes
        manager.updateScanRecord(record);
    }
});
```

### 4. Sync to Firestore

The system automatically syncs to Firestore when:
- Network is available during save
- Background sync runs (every 15 minutes)

Manual sync:
```java
ScanRecordManager manager = ScanRecordManager.getInstance(context);
manager.syncPendingRecords();
```

## Data Storage

### Local Storage (Room Database)
- Fast access
- Works offline
- Stores all scan details
- Location: `/data/data/com.example.ricecue/databases/ricecue_database`

### Cloud Storage (Firebase Firestore)
- Collection: `scan_records`
- Automatic sync when online
- Accessible across devices
- Includes farmer info, disease info, location, treatment

### Image Storage
- Local: `/data/data/com.example.ricecue/files/rice_scans/`
- Cloud: Firebase Storage `/rice_scans/{userId}/{filename}`

## Firestore Data Structure

```javascript
{
  "scan_records": {
    "documentId": {
      "farmerName": "Juan Dela Cruz",
      "farmerId": "uid123456",
      "mobileNumber": "9123456789",
      "diseaseName": "Sheath Blight",
      "severity": "Moderate",
      "treatment": "Copper-Based Fungicide",
      "location": "Paddy 1",
      "barangay": "Calumpang",
      "municipality": "General Luna",
      "province": "Quezon",
      "fullAddress": "123 Street, Calumpang, General Luna, Quezon",
      "dateScanned": 1696950000000,
      "accuracy": 95,
      "treesCount": "25",
      "firebaseImageUrl": "https://...",
      "status": "pending",
      "historyIndex": 1,
      "createdAt": 1696950000000,
      "updatedAt": 1696950000000
    }
  }
}
```

## Integration Points

### Already Integrated
- ✅ `Result.java` - Saves scan records when "Do it later" or "Start treatment" is clicked
- ✅ Automatic farmer info from Firestore user profile
- ✅ Automatic image saving and syncing

### To Integrate (Optional)
- Add scan record viewing in Nav_History
- Export scan records to CSV/Excel
- Generate reports by date range, disease type, or location
- Dashboard analytics using scan data

## Querying Examples

### Get scans by disease
```java
executor.execute(() -> {
    List<ScanRecord> records = scanRecordDao.getByDisease("Sheath Blight");
    // Process records
});
```

### Get scans by date range
```java
long startDate = /* start timestamp */;
long endDate = /* end timestamp */;

executor.execute(() -> {
    List<ScanRecord> records = scanRecordDao.getByDateRange(startDate, endDate);
    // Process records
});
```

### Get scans by status
```java
executor.execute(() -> {
    List<ScanRecord> pendingScans = scanRecordDao.getByStatus("pending");
    List<ScanRecord> treatedScans = scanRecordDao.getByStatus("treated");
    // Process records
});
```

## Notes

- All database operations run on background thread (executor)
- Farmer information is automatically fetched from Firestore user profile
- Images are automatically compressed to 1024x1024 max
- Sync happens automatically when network is available
- Old SharedPreferences data is still maintained for backwards compatibility


