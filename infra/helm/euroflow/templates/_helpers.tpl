{{- define "euroflow.labels" -}}
app.kubernetes.io/part-of: euroflow
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version | quote }}
{{- end }}

{{- define "euroflow.selectorLabels" -}}
app.kubernetes.io/name: {{ .name }}
app.kubernetes.io/instance: {{ .root.Release.Name }}
{{- end }}

{{- define "euroflow.image" -}}
{{- $registry := trimSuffix "/" .root.Values.global.imageRegistry -}}
{{- $repository := trimAll "/" .root.Values.global.imageRepository -}}
{{- $tag := .root.Values.global.imageTag -}}
{{- if $registry -}}
{{ printf "%s/%s/%s:%s" $registry $repository .name $tag }}
{{- else -}}
{{ printf "%s/%s:%s" $repository .name $tag }}
{{- end -}}
{{- end }}

{{- define "euroflow.backendConfigName" -}}
{{ printf "%s-backend-config" .Release.Name }}
{{- end }}

{{- define "euroflow.nginxConfigName" -}}
{{ printf "%s-dashboard-nginx" .Release.Name }}
{{- end }}
