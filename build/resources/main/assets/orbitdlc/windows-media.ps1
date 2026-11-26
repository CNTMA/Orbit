$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
$asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.IsGenericMethodDefinition -and $_.GetParameters().Count -eq 1 -and
    $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
} | Select-Object -First 1

function Wait-WinRt($operation, [type]$resultType) {
    $task = $asTask.MakeGenericMethod($resultType).Invoke($null, @($operation))
    if (!$task.Wait(2500)) { throw 'Media operation timed out' }
    return $task.Result
}

$managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime]
$propertiesType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType=WindowsRuntime]
$streamType = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType=WindowsRuntime]

function Get-Cover($thumbnail) {
    if ($null -eq $thumbnail) { return $null }
    $stream = Wait-WinRt ($thumbnail.OpenReadAsync()) $streamType
    try {
        if ($stream.Size -gt 4194304) { return $null }
        $imageStream = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream.GetInputStreamAt([uint64]0))
        try {
            $image = [Drawing.Image]::FromStream($imageStream)
            try {
                if ($image.Width -gt 4096 -or $image.Height -gt 4096) { return $null }
                $cover = [Drawing.Bitmap]::new(96, 96)
                $output = [IO.MemoryStream]::new()
                try {
                    $graphics = [Drawing.Graphics]::FromImage($cover)
                    try {
                        $graphics.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
                        $side = [Math]::Min($image.Width, $image.Height)
                        $sourceX = [int](($image.Width - $side) / 2)
                        $sourceY = [int](($image.Height - $side) / 2)
                        $graphics.DrawImage($image, [Drawing.Rectangle]::new(0, 0, 96, 96),
                            $sourceX, $sourceY, $side, $side, [Drawing.GraphicsUnit]::Pixel)
                    } finally { $graphics.Dispose() }
                    $cover.Save($output, [Drawing.Imaging.ImageFormat]::Png)
                    return [Convert]::ToBase64String($output.ToArray())
                } finally { $cover.Dispose(); $output.Dispose() }
            } finally { $image.Dispose() }
        } finally { $imageStream.Dispose() }
    } finally { $stream.Dispose() }
}

$coverKey = $null
$coverData = $null
$manager = Wait-WinRt ($managerType::RequestAsync()) $managerType
$session = $null
$dotifySample = $null
$sampleClock = [Diagnostics.Stopwatch]::StartNew()
while ($null -ne ($command = [Console]::ReadLine())) {
    try {
        if ($command -eq 'status' -or $command -eq 'lyrics') {
            $session = $manager.GetCurrentSession()
            if ($null -eq $session -or $session.GetPlaybackInfo().PlaybackStatus -ne 'Playing') {
                foreach ($candidate in $manager.GetSessions()) {
                    if ($candidate.GetPlaybackInfo().PlaybackStatus -eq 'Playing') {
                        $session = $candidate
                        break
                    }
                }
            }
        } elseif ($null -ne $session) {
            switch ($command) {
                'previous' { $null = Wait-WinRt ($session.TrySkipPreviousAsync()) ([bool]) }
                'toggle' { $null = Wait-WinRt ($session.TryTogglePlayPauseAsync()) ([bool]) }
                'next' { $null = Wait-WinRt ($session.TrySkipNextAsync()) ([bool]) }
            }
        }
        if ($null -eq $session) { $coverKey = $null; $coverData = $null; $dotifySample = $null; [Console]::WriteLine('{}'); continue }
        $properties = Wait-WinRt ($session.TryGetMediaPropertiesAsync()) $propertiesType
        $key = ConvertTo-Json -Compress -InputObject @($session.SourceAppUserModelId,
            $properties.Title, $properties.Artist, $properties.AlbumTitle, ($null -ne $properties.Thumbnail))
        if ($coverKey -cne $key) {
            $coverRetryAt = [DateTime]::MinValue; $coverData = $null
            $coverKey = $key
        }
        if ($command -ne 'lyrics' -and !$coverData -and $null -ne $properties.Thumbnail -and [DateTime]::UtcNow -ge $coverRetryAt) {
            $coverRetryAt = [DateTime]::UtcNow.AddSeconds(10)
            try { $coverData = Get-Cover $properties.Thumbnail } catch {
                [Console]::Error.WriteLine($_.Exception.GetBaseException().Message)
            }
        }
        $info = $session.GetPlaybackInfo()
        $controls = $info.Controls
        $timeline = $session.GetTimelineProperties()
        $rate = 1.0
        if ($null -ne $info.PlaybackRate -and $info.PlaybackRate -gt 0) { $rate = [double]$info.PlaybackRate }
        $duration = [long][Math]::Max(0, ($timeline.EndTime - $timeline.StartTime).TotalMilliseconds)
        $position = [long][Math]::Max(0, ($timeline.Position - $timeline.StartTime).TotalMilliseconds)
        $playing = $info.PlaybackStatus -eq 'Playing'
        $estimated = $session.SourceAppUserModelId -eq 'com.dotify.app' -and
            !$controls.IsPlaybackPositionEnabled -and $position -eq 0 -and $duration -gt 0
        $age = -1
        if ($timeline.LastUpdatedTime.Year -gt 2000) {
            $age = ([DateTimeOffset]::UtcNow - $timeline.LastUpdatedTime).TotalMilliseconds
        }
        $known = $position -gt 0 -or $controls.IsPlaybackPositionEnabled -or ($duration -gt 0 -and $age -ge 0 -and $age -lt $duration)
        if ($estimated) {
            # Dotify can publish a duration and a start timestamp while leaving Position at zero.
            $clockKey = ConvertTo-Json -Compress -InputObject @($properties.Title, $properties.Artist, $properties.AlbumTitle, $duration)
            $sampled = $sampleClock.ElapsedMilliseconds
            $stamp = $timeline.LastUpdatedTime.ToUnixTimeMilliseconds()
            $validStamp = $playing -and $age -ge 0 -and $age * $rate -lt $duration
            $changedStamp = $null -ne $dotifySample -and $stamp -ne $dotifySample.stamp
            $restart = $null -ne $dotifySample -and $dotifySample.playing -and $dotifySample.position -ge ($duration - 1100) -and
                $playing -and $age -ge 0 -and $age -lt 1800 -and $stamp -ne $dotifySample.stamp
            if ($null -eq $dotifySample -or $clockKey -cne $dotifySample.key -or $restart -or
                    ($changedStamp -and !$dotifySample.known)) {
                $known = $validStamp
                if ($known) { $position = [long]($age * $rate) }
            } elseif ($dotifySample.known) {
                $position = $dotifySample.position
                if ($playing -and $dotifySample.playing) { $position += [long](($sampled - $dotifySample.sampled) * $rate) }
                $known = $position -lt $duration
            } else {
                $known = $false
            }
            $position = [Math]::Min($position, $duration)
            $dotifySample = @{key = $clockKey; stamp = $stamp; position = $position; sampled = $sampled; playing = $playing; known = $known}
        } else {
            $dotifySample = $null
            if ($known -and $playing -and $age -gt 0) { $position += [long]($age * $rate) }
        }
        if ($duration -gt 0) { $position = [Math]::Min($position, $duration) }
        [Console]::WriteLine((@{
            title = $properties.Title
            artist = $properties.Artist
            cover = $coverData
            album = $properties.AlbumTitle
            source = $session.SourceAppUserModelId
            positionMs = $position
            durationMs = $duration
            rate = $rate
            timeline = $known
            estimatedPosition = $estimated
            playing = $playing
            previous = $controls.IsPreviousEnabled
            toggle = $controls.IsPlayPauseToggleEnabled
            next = $controls.IsNextEnabled
        } | ConvertTo-Json -Compress))
    } catch {
        [Console]::WriteLine('{"error":true}')
    }
}
