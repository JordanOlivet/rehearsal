# Closes the game JVMs of a run dir (scripts/run-commands.sh): java
# processes that started after -Since (Unix seconds) and whose game dir is the
# folder, Gradle's own JVMs left out. A production launch names the folder on
# its command line (--gameDir <dir>); a dev run (ModDevGradle on NeoForge and
# Forge 47, Loom) passes "--gameDir ." or nothing and runs in the folder, so
# the process's working directory is read too. The window is asked to close
# first, so the game can save its options; what is left after 15 s is killed.
param([Parameter(Mandatory)][string]$Root, [Parameter(Mandatory)][long]$Since)

# The working directory of another process of this user, read from its
# process parameters (64-bit layout: the PEB holds their address at 0x20, they
# hold the directory's UNICODE_STRING at 0x38). Null when it cannot be read.
Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
using System.Text;

public static class RehearsalProcessDir {
    [StructLayout(LayoutKind.Sequential)]
    struct BasicInformation {
        public IntPtr ExitStatus;
        public IntPtr PebBaseAddress;
        public IntPtr AffinityMask;
        public IntPtr BasePriority;
        public IntPtr UniqueProcessId;
        public IntPtr InheritedFromUniqueProcessId;
    }

    [DllImport("ntdll.dll")]
    static extern int NtQueryInformationProcess(IntPtr process, int informationClass, ref BasicInformation information,
            int length, out int returned);

    [DllImport("kernel32.dll")]
    static extern IntPtr OpenProcess(int access, bool inherit, int processId);

    [DllImport("kernel32.dll")]
    static extern bool ReadProcessMemory(IntPtr process, IntPtr address, byte[] buffer, IntPtr size, out IntPtr read);

    [DllImport("kernel32.dll")]
    static extern bool CloseHandle(IntPtr handle);

    static byte[] Read(IntPtr process, IntPtr address, int size) {
        byte[] buffer = new byte[size];
        IntPtr read;
        if (!ReadProcessMemory(process, address, buffer, (IntPtr) size, out read) || read.ToInt64() != size) {
            throw new InvalidOperationException("unreadable");
        }
        return buffer;
    }

    public static string Of(int processId) {
        if (IntPtr.Size != 8) {
            return null;
        }
        // PROCESS_QUERY_INFORMATION | PROCESS_VM_READ
        IntPtr process = OpenProcess(0x0410, false, processId);
        if (process == IntPtr.Zero) {
            return null;
        }
        try {
            BasicInformation information = new BasicInformation();
            int returned;
            if (NtQueryInformationProcess(process, 0, ref information, Marshal.SizeOf(information), out returned) != 0) {
                return null;
            }
            IntPtr parameters = (IntPtr) BitConverter.ToInt64(Read(process, information.PebBaseAddress + 0x20, 8), 0);
            byte[] text = Read(process, parameters + 0x38, 16);
            int length = BitConverter.ToUInt16(text, 0);
            IntPtr chars = (IntPtr) BitConverter.ToInt64(text, 8);
            return Encoding.Unicode.GetString(Read(process, chars, length));
        } catch (Exception) {
            return null;
        } finally {
            CloseHandle(process);
        }
    }
}
'@

$folder = ($Root -replace '/', '\').TrimEnd('\')
$startTime = [DateTimeOffset]::FromUnixTimeSeconds($Since).LocalDateTime
$games = @(Get-CimInstance Win32_Process -Filter "Name = 'java.exe' OR Name = 'javaw.exe'" | Where-Object {
    $_.CommandLine -and $_.CommandLine -notmatch 'GradleDaemon|GradleWrapperMain|GradleWorkerMain' -and
    $_.CreationDate -ge $startTime
} | ForEach-Object {
    $how = $null
    if (($_.CommandLine -replace '/', '\').IndexOf($folder, [StringComparison]::OrdinalIgnoreCase) -ge 0) {
        $how = 'command line'
    } else {
        $dir = [RehearsalProcessDir]::Of([int]$_.ProcessId)
        if ($dir -and $dir.TrimEnd('\').Equals($folder, [StringComparison]::OrdinalIgnoreCase)) {
            $how = 'working directory'
        }
    }
    if ($how) { [pscustomobject]@{ ProcessId = $_.ProcessId; How = $how } }
})
if ($games.Count -eq 0) {
    "no game JVM of $folder to close"
    exit 0
}
foreach ($g in $games) {
    $p = Get-Process -Id $g.ProcessId -ErrorAction SilentlyContinue
    if ($p -and $p.MainWindowHandle -ne 0) { [void]$p.CloseMainWindow() }
}
$deadline = (Get-Date).AddSeconds(15)
while ((Get-Date) -lt $deadline -and @($games | Where-Object { Get-Process -Id $_.ProcessId -ErrorAction SilentlyContinue }).Count -gt 0) {
    Start-Sleep -Milliseconds 500
}
foreach ($g in $games) {
    if (Get-Process -Id $g.ProcessId -ErrorAction SilentlyContinue) {
        Stop-Process -Id $g.ProcessId -Force
        "killed game JVM $($g.ProcessId) (found by its $($g.How))"
    } else {
        "closed game JVM $($g.ProcessId) (found by its $($g.How))"
    }
}
