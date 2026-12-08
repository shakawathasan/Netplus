package com.example.network

object OuiVendorLookup {
    private val ouiMap: Map<String, String> = mapOf(
        "00:0C:29" to "VMware, Inc.",
        "00:50:56" to "VMware, Inc.",
        "00:15:5D" to "Microsoft (Hyper-V)",
        "08:00:27" to "Oracle VirtualBox",
        "52:54:00" to "QEMU / KVM Virtual NIC",
        "B8:27:EB" to "Raspberry Pi Foundation",
        "DC:A6:32" to "Raspberry Pi Trading",
        "E4:5F:01" to "Raspberry Pi Trading",
        "28:CD:C1" to "Raspberry Pi Trading",
        "24:0A:C4" to "Espressif Systems (IoT)",
        "30:AE:A4" to "Espressif Systems (IoT)",
        "AC:67:B2" to "Espressif Systems (IoT)",
        "EC:FA:BC" to "Espressif Systems (IoT)",
        "7C:DF:A1" to "Espressif Systems (IoT)",
        "A4:83:E7" to "Apple, Inc.",
        "F0:18:98" to "Apple, Inc.",
        "28:CF:E9" to "Apple, Inc.",
        "8C:85:90" to "Apple, Inc.",
        "3C:22:FB" to "Apple, Inc.",
        "AC:BC:32" to "Apple, Inc.",
        "14:7D:DA" to "Apple, Inc.",
        "DC:A9:04" to "Apple, Inc.",
        "F4:F5:D8" to "Google, Inc.",
        "54:60:09" to "Google, Inc.",
        "3C:5A:B4" to "Google, Inc.",
        "00:1A:11" to "Google, Inc.",
        "D8:6C:63" to "Google, Inc.",
        "CC:2D:B7" to "Samsung Electronics",
        "5C:49:79" to "Samsung Electronics",
        "D0:22:BE" to "Samsung Electronics",
        "84:25:DB" to "Samsung Electronics",
        "B0:BE:76" to "TP-Link Technologies",
        "50:C7:BF" to "TP-Link Technologies",
        "E8:48:B8" to "TP-Link Technologies",
        "C0:06:C3" to "TP-Link Technologies",
        "98:DA:C4" to "TP-Link Technologies",
        "C0:56:27" to "Belkin / Linksys",
        "00:14:6C" to "Netgear, Inc.",
        "28:C6:8E" to "Netgear, Inc.",
        "9C:3D:CF" to "Netgear, Inc.",
        "78:8A:20" to "Ubiquiti Networks",
        "F0:9F:C2" to "Ubiquiti Networks",
        "04:18:D6" to "Ubiquiti Networks",
        "FC:EC:DA" to "Ubiquiti Networks",
        "AC:22:0B" to "ASUSTek Computer",
        "04:D4:C4" to "ASUSTek Computer",
        "2C:FD:A1" to "ASUSTek Computer",
        "3C:D9:2B" to "Hewlett Packard",
        "00:1E:58" to "D-Link Corporation",
        "1C:7E:E5" to "D-Link Corporation",
        "00:11:32" to "Synology Incorporated",
        "00:1D:7D" to "Giga-Byte Technology",
        "B4:2E:99" to "Giga-Byte Technology",
        "00:26:B9" to "Dell Inc.",
        "F8:BC:12" to "Dell Inc.",
        "3C:97:0E" to "Lenovo",
        "00:E0:4C" to "Realtek Semiconductor",
        "00:17:88" to "Signify (Philips Hue)",
        "EC:B5:FA" to "Signify (Philips Hue)",
        "18:B4:30" to "Google Nest",
        "50:EC:50" to "Xiaomi Communications",
        "64:09:80" to "Xiaomi Communications",
        "00:0E:C6" to "ASIX Electronics",
        "00:09:B0" to "Onkyo Corporation",
        "B8:AE:ED" to "Elitegroup Computer",
        "00:1B:63" to "Apple, Inc.",
        "00:19:E3" to "Apple, Inc.",
        "74:DA:38" to "Edimax Technology",
        "00:25:90" to "Super Micro Computer",
        "00:1C:42" to "Parallels, Inc.",
        "00:05:9A" to "Cisco Systems",
        "00:1B:D5" to "Cisco Systems",
        "F4:CF:E2" to "Cisco Systems",
        "68:FF:7B" to "TP-Link Technologies",
        "44:65:0D" to "Amazon Technologies",
        "FC:65:DE" to "Amazon Technologies",
        "74:C2:46" to "Amazon Technologies"
    )

    fun lookupVendor(macAddress: String): String? {
        val normalized = macAddress.uppercase().trim()
        if (normalized.length < 8 || !normalized.contains(":")) return null
        val prefix = normalized.substring(0, 8)
        return ouiMap[prefix]
    }

    fun inferDeviceType(
        hostname: String,
        manufacturer: String,
        openPorts: List<Int>,
        isGateway: Boolean,
        isLocalDevice: Boolean
    ): String {
        if (isGateway) return "Router / Gateway"
        if (isLocalDevice) return "This Android Device"
        val lowerHost = hostname.lowercase()
        val lowerVendor = manufacturer.lowercase()
        return when {
            lowerHost.contains("iphone") || lowerHost.contains("ipad") || lowerHost.contains("galaxy") || lowerHost.contains("pixel") || lowerHost.contains("android") -> "Mobile / Tablet"
            lowerHost.contains("macbook") || lowerHost.contains("imac") || lowerHost.contains("desktop") || lowerHost.contains("laptop") || lowerHost.contains("workstation") -> "Workstation / PC"
            lowerHost.contains("chromecast") || lowerHost.contains("appletv") || lowerHost.contains("roku") || lowerHost.contains("bravia") || 8008 in openPorts || 8009 in openPorts -> "Smart TV / Media"
            554 in openPorts -> "IP Camera / Streamer"
            631 in openPorts || 9100 in openPorts || 515 in openPorts || lowerHost.contains("printer") || lowerHost.contains("epson") || lowerHost.contains("hp") || lowerHost.contains("canon") -> "Network Printer"
            lowerVendor.contains("synology") || 548 in openPorts || 445 in openPorts || 2049 in openPorts -> "NAS / File Server"
            1883 in openPorts || 8883 in openPorts || lowerVendor.contains("espressif") || lowerVendor.contains("hue") || lowerVendor.contains("nest") -> "IoT / Smart Home"
            22 in openPorts && (80 in openPorts || 443 in openPorts || 8080 in openPorts) -> "Server / Appliance"
            3389 in openPorts || 5900 in openPorts -> "Remote Workstation"
            else -> "Network Endpoint"
        }
    }

    fun inferVendorFromHostname(hostname: String): String? {
        val h = hostname.lowercase()
        return when {
            h.contains("iphone") || h.contains("ipad") || h.contains("macbook") || h.contains("apple") -> "Apple (Hostname Hint)"
            h.contains("galaxy") || h.contains("samsung") -> "Samsung (Hostname Hint)"
            h.contains("pixel") || h.contains("chromecast") || h.contains("nest") -> "Google (Hostname Hint)"
            h.contains("tp-link") || h.contains("deco") || h.contains("archer") -> "TP-Link (Hostname Hint)"
            h.contains("asus") -> "ASUS (Hostname Hint)"
            h.contains("netgear") || h.contains("orbi") -> "Netgear (Hostname Hint)"
            h.contains("unifi") || h.contains("ubnt") -> "Ubiquiti (Hostname Hint)"
            h.contains("synology") || h.contains("diskstation") -> "Synology (Hostname Hint)"
            h.contains("raspberrypi") -> "Raspberry Pi (Hostname Hint)"
            h.contains("esp_") || h.contains("espressif") -> "Espressif IoT (Hostname Hint)"
            else -> null
        }
    }
}
