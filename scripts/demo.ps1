param([string]$BaseUrl = 'http://localhost:8080')

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Net.Http
$client = [Net.Http.HttpClient]::new()
$client.Timeout = [TimeSpan]::FromSeconds(15)
$base = $BaseUrl.TrimEnd('/')
$runId = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$tag = "cleanup-$runId"
$password = 'Development-Only-Demo-42'

function Start-Request($method, $path, $token, $body) {
    $request = [Net.Http.HttpRequestMessage]::new([Net.Http.HttpMethod]::new($method), "$base$path")
    if ($token) {
        $request.Headers.Authorization = [Net.Http.Headers.AuthenticationHeaderValue]::new('Bearer', $token)
    }
    if ($null -ne $body) {
        $payload = ConvertTo-Json -InputObject $body -Depth 8 -Compress
        $request.Content = [Net.Http.StringContent]::new($payload, [Text.Encoding]::UTF8, 'application/json')
    }
    [PSCustomObject]@{ Request = $request; Path = $path; Task = $client.SendAsync($request) }
}

function Complete-Request($pending) {
    try {
        $response = $pending.Task.GetAwaiter().GetResult()
        try {
            $raw = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
            $body = if ($raw) { ConvertFrom-Json -InputObject $raw }
            [PSCustomObject]@{ Status = [int]$response.StatusCode; Body = $body }
        } finally {
            $response.Dispose()
        }
    } finally {
        $pending.Request.Dispose()
    }
}

function Send-Json($method, $path, $token, $body, $expected) {
    $result = Complete-Request (Start-Request $method $path $token $body)
    if ($result.Status -ne $expected) {
        throw "$method $path returned $($result.Status), expected $expected. API code $($result.Body.code)."
    }
    $result.Body
}

function New-DemoAccount($name, $role) {
    $email = "$name-$runId@example.test"
    $null = Send-Json POST '/api/auth/register' $null @{
        displayName = $name
        email = $email
        password = $password
        role = $role
    } 201
    (Send-Json POST '/api/auth/login' $null @{ email = $email; password = $password } 200).accessToken
}

function New-DemoShift($title, $start) {
    Send-Json POST '/api/listings' $organizer @{
        eventId = $event.id
        title = $title
        description = 'Meet at the north entrance. Collect litter in pairs.'
        causeTags = @('environment', $tag)
        startsAt = $start.ToString('o')
        endsAt = $start.AddHours(2).ToString('o')
        capacity = 2
    } 201
}

try {
    $null = Send-Json GET '/actuator/health' $null $null 200
    $organizer = New-DemoAccount 'organizer' 'ORGANIZER'
    $other = New-DemoAccount 'competing-organizer' 'ORGANIZER'
    $volunteerA = New-DemoAccount 'volunteer-a' 'VOLUNTEER'
    $volunteerB = New-DemoAccount 'volunteer-b' 'VOLUNTEER'
    $volunteerC = New-DemoAccount 'volunteer-c' 'VOLUNTEER'

    $null = Send-Json POST '/api/profiles' $organizer @{
        organizationName = 'River Park Helpers'
        email = "contact-$runId@example.test"
        mission = 'Care for the river and its trails.'
        causeTags = @('environment', $tag)
    } 201
    $event = Send-Json POST '/api/events' $organizer @{
        title = 'River Cleanup'
        description = 'Collect and sort litter from the riverbank.'
        location = 'River Park north entrance'
        causeTags = @('environment', $tag)
    } 201
    $start = [DateTimeOffset]::UtcNow.AddDays(1)
    $shift = New-DemoShift 'Two-place cleanup' $start
    $null = Send-Json GET "/api/listings/$($shift.id)" $volunteerA $null 404
    $null = Send-Json POST "/api/events/$($event.id)/publish" $organizer $null 200
    $discovery = Send-Json GET "/api/listings/discover?tag=$tag" $volunteerA $null 200
    if ($discovery.items.Count -ne 1 -or $discovery.items[0].id -ne $shift.id) { throw 'Unexpected discovery results.' }

    $signup = Send-Json POST "/api/listings/$($shift.id)/signups" $volunteerA $null 201
    $cancel = "/api/listings/$($shift.id)/cancel"
    $null = Send-Json POST $cancel $other $null 403
    $null = Send-Json POST $cancel $organizer $null 200
    $null = Send-Json POST $cancel $organizer $null 200
    $history = Send-Json GET '/api/signups/mine' $volunteerA $null 200
    $inbox = Send-Json GET '/api/notifications?unread=true' $volunteerA $null 200
    if ($history.items[0].id -ne $signup.id -or $history.items[0].status -ne 'CANCELLED' -or
        $inbox.totalElements -ne 1 -or $inbox.items[0].signupId -ne $signup.id) {
        throw 'Cancellation did not produce the expected history and single notification.'
    }
    Write-Host "Shift $($shift.id) published, joined and cancelled. Other organizer received 403. Volunteer received one notification."

    $race = New-DemoShift 'Final-place cleanup' ($start.AddDays(1))
    $raceSignup = "/api/listings/$($race.id)/signups"
    $null = Send-Json POST $raceSignup $volunteerA $null 201
    $first = Start-Request POST $raceSignup $volunteerB $null
    $second = Start-Request POST $raceSignup $volunteerC $null
    $outcomes = @((Complete-Request $first), (Complete-Request $second))
    $accepted = @($outcomes | Where-Object Status -eq 201)
    $conflicts = @($outcomes | Where-Object { $_.Status -eq 409 -and $_.Body.code -eq 'SHIFT_FULL' })
    if ($accepted.Count -ne 1 -or $conflicts.Count -ne 1) { throw 'Expected one 201 and one SHIFT_FULL conflict.' }
    $roster = Send-Json GET "/api/listings/$($race.id)/roster" $organizer $null 200
    if (@($roster.items | Where-Object status -eq 'CONFIRMED').Count -ne 2) { throw 'Expected exactly two confirmed places.' }
    Write-Host "Shift $($race.id) final-place race returned one 201 and one 409. Roster has exactly two confirmed sign-ups."
} finally {
    $client.Dispose()
}
