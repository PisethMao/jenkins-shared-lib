{{- /* ==========================================
     TRIVY CONTAINER SECURITY REPORT
     NexPress DevSecOps
     ========================================== */ -}}

{{- /* 1. Initialize vulnerability counters */ -}}

{{- $critical := 0 }}
{{- $high := 0 }}
{{- $medium := 0 }}
{{- $low := 0 }}
{{- $unknown := 0 }}
{{- $fixable := 0 }}

{{- /* 2. Count vulnerabilities */ -}}

{{- range . }}
    {{- range .Vulnerabilities }}

        {{- if eq .Severity "CRITICAL" }}
            {{- $critical = add $critical 1 }}

        {{- else if eq .Severity "HIGH" }}
            {{- $high = add $high 1 }}

        {{- else if eq .Severity "MEDIUM" }}
            {{- $medium = add $medium 1 }}

        {{- else if eq .Severity "LOW" }}
            {{- $low = add $low 1 }}

        {{- else }}
            {{- $unknown = add $unknown 1 }}

        {{- end }}

        {{- if .FixedVersion }}
            {{- $fixable = add $fixable 1 }}
        {{- end }}

    {{- end }}
{{- end }}

{{- $total := add $critical $high $medium $low $unknown }}
{{- $artifact := "Container Image" }}

{{- if . }}
    {{- $artifact = (index . 0).Target }}
{{- end }}

<!DOCTYPE html>
<html lang="en">

<head>

    <meta charset="UTF-8">

    <meta
        name="viewport"
        content="width=device-width, initial-scale=1"
    >

    <title>
        Trivy Security Report
    </title>

    <!-- External stylesheet for Jenkins CSP -->
    <link
        rel="stylesheet"
        href="trivy-report.css"
    >

</head>

<body>

    <!-- ======================================
         3. CSS-only severity filters
         ====================================== -->

    <input
        class="flt"
        type="radio"
        name="f"
        id="f-all"
        aria-label="All vulnerabilities"
        checked
    >

    <input
        class="flt"
        type="radio"
        name="f"
        id="f-crit"
        aria-label="Critical vulnerabilities"
    >

    <input
        class="flt"
        type="radio"
        name="f"
        id="f-high"
        aria-label="High vulnerabilities"
    >

    <input
        class="flt"
        type="radio"
        name="f"
        id="f-med"
        aria-label="Medium vulnerabilities"
    >

    <input
        class="flt"
        type="radio"
        name="f"
        id="f-low"
        aria-label="Low vulnerabilities"
    >

    <input
        class="flt"
        type="radio"
        name="f"
        id="f-fix"
        aria-label="Fixable vulnerabilities"
    >


    <div class="wrap">

        <!-- ==================================
             4. Report header
             ================================== -->

        <header>

            <div class="brand">

                <div class="logo">
                    T
                </div>

                <div>

                    <h1>
                        Container Security Report
                    </h1>

                    <div class="sub mono">
                        {{ escapeXML $artifact }}
                    </div>

                    <div class="sub">
                        DevSecOps Pipeline
                    </div>

                </div>

            </div>

            <div class="meta">

                Generated:
                <b>
                    {{ now | date "2006-01-02 15:04:05 MST" }}
                </b>

                <br>

                Scanner:
                <b>Trivy</b>

                <br>

                Scan targets:
                <b>{{ len . }}</b>

            </div>

        </header>


        <!-- ==================================
             5. Security assessment
             ================================== -->

        {{ if not . }}

        <div class="verdict warn">

            <span class="dot"></span>

            <div>

                <strong>
                    No scan targets returned
                </strong>

                <div class="sub">
                    Verify the scanner configuration
                    and generated JSON report.
                </div>

            </div>

        </div>

        {{ else if or (gt $critical 0) (gt $high 0) }}

        <div class="verdict fail">

            <span class="dot"></span>

            <div>

                <strong>
                    Action Required
                </strong>

                <div class="sub">

                    Found {{ $critical }} Critical and
                    {{ $high }} High vulnerabilities.

                    Review affected packages
                    before deployment.

                </div>

            </div>

        </div>

        {{ else if gt $total 0 }}

        <div class="verdict warn">

            <span class="dot"></span>

            <div>

                <strong>
                    Security Review Recommended
                </strong>

                <div class="sub">

                    {{ $total }} vulnerabilities detected.

                    {{ $fixable }} findings have
                    available fixes.

                </div>

            </div>

        </div>

        {{ else }}

        <div class="verdict pass">

            <span class="dot"></span>

            <div>

                <strong>
                    No Vulnerabilities Detected
                </strong>

                <div class="sub">
                    No vulnerabilities were reported
                    for the configured scan severities.
                </div>

            </div>

        </div>

        {{ end }}


        <!-- ==================================
             6. Vulnerability summary cards
             ================================== -->

        <div class="cards">

            <div class="card tot">
                <div class="n">{{ $total }}</div>
                <div class="l">Total Findings</div>
            </div>

            <div class="card crit">
                <div class="n">{{ $critical }}</div>
                <div class="l">Critical</div>
            </div>

            <div class="card high">
                <div class="n">{{ $high }}</div>
                <div class="l">High</div>
            </div>

            <div class="card med">
                <div class="n">{{ $medium }}</div>
                <div class="l">Medium</div>
            </div>

            <div class="card low">
                <div class="n">{{ $low }}</div>
                <div class="l">Low</div>
            </div>

            <div class="card fix">
                <div class="n">{{ $fixable }}</div>
                <div class="l">Fix Available</div>
            </div>

        </div>


        <!-- ==================================
             7. Severity distribution
             ================================== -->

        {{ if gt $total 0 }}

        <div class="dist">

            <div class="title">

                <span>
                    Severity Distribution
                </span>

                <span>
                    {{ div (mul $fixable 100) $total }}%
                    Fixable
                </span>

            </div>

            <div class="bar">

                {{ if gt $critical 0 }}

                <span
                    class="bg-crit w-{{ max 1 (div (mul $critical 100) $total) }}"
                    title="Critical: {{ $critical }}"
                ></span>

                {{ end }}

                {{ if gt $high 0 }}

                <span
                    class="bg-high w-{{ max 1 (div (mul $high 100) $total) }}"
                    title="High: {{ $high }}"
                ></span>

                {{ end }}

                {{ if gt $medium 0 }}

                <span
                    class="bg-med w-{{ max 1 (div (mul $medium 100) $total) }}"
                    title="Medium: {{ $medium }}"
                ></span>

                {{ end }}

                {{ if gt $low 0 }}

                <span
                    class="bg-low w-{{ max 1 (div (mul $low 100) $total) }}"
                    title="Low: {{ $low }}"
                ></span>

                {{ end }}

                {{ if gt $unknown 0 }}

                <span
                    class="bg-unk w-{{ max 1 (div (mul $unknown 100) $total) }}"
                    title="Unknown: {{ $unknown }}"
                ></span>

                {{ end }}

            </div>

            <div class="legend">

                <span>
                    <i class="bg-crit"></i>
                    Critical {{ $critical }}
                </span>

                <span>
                    <i class="bg-high"></i>
                    High {{ $high }}
                </span>

                <span>
                    <i class="bg-med"></i>
                    Medium {{ $medium }}
                </span>

                <span>
                    <i class="bg-low"></i>
                    Low {{ $low }}
                </span>

                {{ if gt $unknown 0 }}

                <span>
                    <i class="bg-unk"></i>
                    Unknown {{ $unknown }}
                </span>

                {{ end }}

            </div>

        </div>

        {{ end }}


        <!-- ==================================
             8. Filter buttons
             ================================== -->

        {{ if gt $total 0 }}

        <div class="filters">

            <span class="lbl">
                Filter Results
            </span>

            <label class="chip" for="f-all">
                All ({{ $total }})
            </label>

            {{ if gt $critical 0 }}

            <label class="chip" for="f-crit">
                Critical ({{ $critical }})
            </label>

            {{ end }}

            {{ if gt $high 0 }}

            <label class="chip" for="f-high">
                High ({{ $high }})
            </label>

            {{ end }}

            {{ if gt $medium 0 }}

            <label class="chip" for="f-med">
                Medium ({{ $medium }})
            </label>

            {{ end }}

            {{ if gt $low 0 }}

            <label class="chip" for="f-low">
                Low ({{ $low }})
            </label>

            {{ end }}

            <label class="chip" for="f-fix">
                Fixable ({{ $fixable }})
            </label>

        </div>

        {{ end }}


        <!-- ==================================
             9. Individual scan targets
             ================================== -->

        {{ range . }}

        {{- $targetCritical := 0 }}
        {{- $targetHigh := 0 }}
        {{- $targetMedium := 0 }}
        {{- $targetLow := 0 }}
        {{- $targetUnknown := 0 }}

        {{- range .Vulnerabilities }}

            {{- if eq .Severity "CRITICAL" }}
                {{- $targetCritical = add $targetCritical 1 }}

            {{- else if eq .Severity "HIGH" }}
                {{- $targetHigh = add $targetHigh 1 }}

            {{- else if eq .Severity "MEDIUM" }}
                {{- $targetMedium = add $targetMedium 1 }}

            {{- else if eq .Severity "LOW" }}
                {{- $targetLow = add $targetLow 1 }}

            {{- else }}
                {{- $targetUnknown = add $targetUnknown 1 }}

            {{- end }}

        {{- end }}

        <details class="target" open>

            <summary>

                <span class="tname mono">
                    {{ escapeXML .Target }}
                </span>

                <span class="ttype">
                    {{ escapeXML (printf "%s" .Class) }}

                    {{ if .Type }}
                        · {{ escapeXML (printf "%s" .Type) }}
                    {{ end }}
                </span>

                <span class="pills">

                    {{ if gt $targetCritical 0 }}

                    <span class="pill c">
                        {{ $targetCritical }} C
                    </span>

                    {{ end }}

                    {{ if gt $targetHigh 0 }}

                    <span class="pill h">
                        {{ $targetHigh }} H
                    </span>

                    {{ end }}

                    {{ if gt $targetMedium 0 }}

                    <span class="pill m">
                        {{ $targetMedium }} M
                    </span>

                    {{ end }}

                    {{ if gt $targetLow 0 }}

                    <span class="pill l">
                        {{ $targetLow }} L
                    </span>

                    {{ end }}

                    {{ if gt $targetUnknown 0 }}

                    <span class="sev UNKNOWN">
                        {{ $targetUnknown }} U
                    </span>

                    {{ end }}

                    {{ if not .Vulnerabilities }}

                    <span class="pill ok">
                        No findings
                    </span>

                    {{ end }}

                </span>

            </summary>


            <!-- ==============================
                 10. Vulnerability table
                 ============================== -->

            {{ if .Vulnerabilities }}

            <table class="tbl">

                <thead>

                    <tr>
                        <th>Severity</th>
                        <th>Vulnerability</th>
                        <th>Package</th>
                        <th>Installed → Fixed</th>
                        <th>Description</th>
                        <th>Published</th>
                    </tr>

                </thead>

                <tbody>

                    {{ range .Vulnerabilities }}

                    {{- $score := 0.0 }}

                    {{- range $source, $cvss := .CVSS }}

                        {{- if gt $cvss.V3Score $score }}
                            {{- $score = $cvss.V3Score }}
                        {{- end }}

                    {{- end }}

                    <tr class="v s-{{ escapeXML .Severity }}{{ if .FixedVersion }} fixable{{ end }}">


                        <!-- Severity and CVSS -->

                        <td>

                            <span class="sev {{ escapeXML .Severity }}">
                                {{ escapeXML .Severity }}
                            </span>

                            {{ if gt $score 0.0 }}

                            <br>

                            <span class="score">
                                CVSS
                                <b>
                                    {{ printf "%.1f" $score }}
                                </b>
                            </span>

                            {{ end }}

                        </td>


                        <!-- Vulnerability identifier -->

                        <td class="mono">

                            {{ if regexMatch "^CVE-[0-9]{4}-[0-9]+$" .VulnerabilityID }}

                            <a
                                href="https://nvd.nist.gov/vuln/detail/{{ .VulnerabilityID }}"
                                target="_blank"
                                rel="noopener noreferrer"
                            >
                                {{ escapeXML .VulnerabilityID }}
                            </a>

                            {{ else }}

                                {{ escapeXML .VulnerabilityID }}

                            {{ end }}

                        </td>


                        <!-- Package information -->

                        <td>

                            <span class="pkg mono">
                                {{ escapeXML .PkgName }}
                            </span>

                            {{ if .PkgPath }}

                            <span class="path">
                                {{ escapeXML .PkgPath }}
                            </span>

                            {{ end }}

                        </td>


                        <!-- Installed and fixed versions -->

                        <td class="mono nowrap">

                            <span class="ver-old">
                                {{ escapeXML .InstalledVersion }}
                            </span>

                            <span class="arrow">
                                →
                            </span>

                            {{ if .FixedVersion }}

                            <span class="ver-new">
                                {{ escapeXML .FixedVersion }}
                            </span>

                            {{ else }}

                            <span class="nofix">
                                No fix reported
                            </span>

                            {{ end }}

                        </td>


                        <!-- Vulnerability description -->

                        <td>

                            <div class="vtitle">

                                {{ if .Title }}

                                    {{ escapeXML .Title }}

                                {{ else }}

                                    {{ escapeXML .VulnerabilityID }}

                                {{ end }}

                            </div>

                            {{ if .Description }}

                            <div class="desc">
                                {{ escapeXML .Description }}
                            </div>

                            {{ end }}


                            <!-- References -->

                            {{ if .References }}

                            <details class="more">

                                <summary>
                                    References
                                    ({{ len .References }})
                                </summary>

                                <ul class="refs">

                                    {{ range .References }}

                                    <li>
                                        {{ escapeXML . }}
                                    </li>

                                    {{ end }}

                                </ul>

                            </details>

                            {{ end }}

                        </td>


                        <!-- Published date -->

                        <td class="date">

                            {{ with .PublishedDate }}

                                {{ .Format "2006-01-02" }}

                            {{ else }}

                                N/A

                            {{ end }}

                        </td>

                    </tr>

                    {{ end }}

                </tbody>

            </table>

            {{ else }}

            <div class="empty">

                No vulnerabilities reported
                for this scan target.

            </div>

            {{ end }}

        </details>

        {{ end }}


        <!-- ==================================
             11. Report footer
             ================================== -->

        <footer>

            <p>
                Generated by Trivy Container Security Scanner
            </p>

            <p>
                DevSecOps · Jenkins CI/CD · Shared Library
            </p>

            <p>
                Assessment reflects the configured scanners,
                severity filters and vulnerability database.
            </p>

        </footer>

    </div>

</body>

</html>