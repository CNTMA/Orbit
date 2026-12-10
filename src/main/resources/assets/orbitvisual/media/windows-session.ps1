$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object Text.UTF8Encoding($false)
$barSource = [Console]::In.ReadLine()
$bar = $null
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime]
$propertiesType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType=WindowsRuntime]
$asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1 -and
    $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation' + [char]96 + '1'
} | Select-Object -First 1
function Await-Result($operation, $type) {
    $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
    if (!$task.Wait(3500)) { throw 'Media session timeout' }
    $task.Result
}
$manager = Await-Result ($managerType::RequestAsync()) $managerType
$metadata = $null
$metadataTask = $null
$metadataSession = $null
$metadataAt = 0
$metadataDuration = 0
$mediaAsTask = $asTask.MakeGenericMethod($propertiesType)
while ($true) {
    $sample = $null
    try {
        $session = $manager.GetCurrentSession()
        if ($env:ORBIT_LYRICS_PLAYER -eq 'dotify') {
            $session = $manager.GetSessions() | Where-Object { $_.SourceAppUserModelId -eq 'com.dotify.app' } | Select-Object -First 1
        } elseif (!$session -or $session.GetPlaybackInfo().PlaybackStatus.ToString() -ne 'Playing') {
            foreach ($candidate in $manager.GetSessions()) {
                if ($candidate.GetPlaybackInfo().PlaybackStatus.ToString() -eq 'Playing') {
                    $session = $candidate
                    break
                }
            }
        }
        if ($session) {
            $id = $session.SourceAppUserModelId
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $now = [DateTimeOffset]::UtcNow
            $duration = ($timeline.EndTime - $timeline.StartTime).TotalMilliseconds
            if ($id -ne $metadataSession -or [Math]::Abs($duration - $metadataDuration) -gt 1000) {
                $metadata = $null
                $metadataTask = $null
                $metadataSession = $id
                $metadataDuration = $duration
                $metadataAt = 0
            }
            if ($null -ne $metadataTask -and $metadataTask.IsCompleted) {
                if ($metadataTask.Status.ToString() -eq 'RanToCompletion') { $metadata = $metadataTask.Result }
                $metadataTask = $null
            }
            $wall = $now.ToUnixTimeMilliseconds()
            if (($null -eq $metadataTask -and $wall - $metadataAt -ge 400) -or $wall - $metadataAt -gt 3500) {
                $metadataAt = $wall
                $metadataTask = $mediaAsTask.Invoke($null, @($session.TryGetMediaPropertiesAsync()))
                if ($metadataTask.IsCompleted -and $metadataTask.Status.ToString() -eq 'RanToCompletion') {
                    $metadata = $metadataTask.Result
                    $metadataTask = $null
                }
            }
            $media = $metadata
            $rate = $playback.PlaybackRate
            if ($null -eq $rate) { $rate = 1.0 }
            $playing = $playback.PlaybackStatus.ToString() -eq 'Playing'
            $position = ($timeline.Position - $timeline.StartTime).TotalMilliseconds
            if ($media.Title -and $timeline.LastUpdatedTime.Year -gt 1970 -and
                ($playing -or $playback.PlaybackStatus.ToString() -eq 'Paused')) {
                if ($playing) {
                    $position += [Math]::Max(0, ($now - $timeline.LastUpdatedTime).TotalMilliseconds) * $rate
                }
                $sample = @{
                    session = $id; raw = [long]($timeline.Position - $timeline.StartTime).TotalMilliseconds
                    title = $media.Title; artist = $media.Artist; album = $media.AlbumTitle
                    duration = [long]$duration; position = [long]$position; playing = $playing
                    rate = [double]$rate; measured = $now.ToUnixTimeMilliseconds()
                }
                if ($id -eq 'com.dotify.app' -and $duration -gt 0) {
                    if ($barSource) {
                        try {
                            Add-Type -AssemblyName UIAutomationClient,UIAutomationTypes,WindowsBase,System.Drawing
                            $refs = @([Windows.Automation.AutomationElement].Assembly.Location,
                                [Windows.Automation.ControlType].Assembly.Location, [Windows.Rect].Assembly.Location,
                                [Drawing.Bitmap].Assembly.Location, 'System.dll', 'System.Core.dll')
                            Add-Type -TypeDefinition ([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($barSource))) -ReferencedAssemblies $refs
                            $bar = [DotifyBar]::new()
                        } catch { $bar = $null }
                        $barSource = $null
                    }
                    if ($null -ne $bar) {
                        $reading = $bar.Poll(($media.Artist + [char]0 + $media.Title + [char]0 + $duration))
                        if ($null -ne $reading) {
                            $sample.barPosition = [long]($reading.Fraction * $duration)
                            $sample.barTime = $reading.Measured
                            $sample.barStep = [long][Math]::Ceiling($duration / $reading.Width)
                        }
                    }
                }
            }
        }
    } catch { $sample = $null }
    if ($null -eq $sample) { [Console]::WriteLine('{}') }
    else { [Console]::WriteLine((ConvertTo-Json -Compress -InputObject $sample)) }
    if ($null -eq $session) { Start-Sleep -Milliseconds 400 }
    elseif ($sample.session -eq 'com.dotify.app') { Start-Sleep -Milliseconds 65 }
    else { Start-Sleep -Milliseconds 100 }
}
