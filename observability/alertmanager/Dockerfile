FROM node@sha256:2eff7bfe375e165896a9398f15ec98647a1882909c9fb31fca16dd3e1dfe3624 AS frontend

WORKDIR /src

RUN git clone --depth 1 --branch v0.35.1 \
    https://github.com/prometheus/alertmanager.git . \
    && test "$(git rev-parse HEAD)" = "cc2a702d3833dcdb115465827b2820cdef8a0a38"

WORKDIR /src/ui/app

RUN npm ci --no-audit --no-fund \
    && npm run build \
    && test -d dist

WORKDIR /src/ui/mantine-ui

RUN npm ci --no-audit --no-fund \
    && npm run build \
    && test -s ../app/dist/mantine/index.html.gz \
    && test -s ../app/dist/elm/index.html.gz

FROM golang@sha256:87c65a688975c0b1d4585d204874c45ca78354670e3a5f11368c5a492303d696 AS builder
ENV GOTOOLCHAIN=local
RUN apk add --no-cache git ca-certificates build-base

WORKDIR /src

RUN git clone --depth 1 --branch v0.35.1 \
    https://github.com/prometheus/alertmanager.git . \
    && test "$(git rev-parse HEAD)" = "cc2a702d3833dcdb115465827b2820cdef8a0a38"

RUN go get golang.org/x/net@v0.62.0 \
    && go mod tidy \
    && go mod verify \
    && test "$(go list -m -f '{{.Version}}' golang.org/x/net)" = "v0.62.0"

COPY --from=frontend /src/ui/app/dist /src/ui/app/dist


ENV CGO_ENABLED=0
ENV GOMAXPROCS=3

RUN go build -mod=readonly -trimpath \
    -ldflags="-s -w -X github.com/prometheus/common/version.Version=0.35.1 -X github.com/prometheus/common/version.Branch=euroflow-patched -X github.com/prometheus/common/version.Revision=cc2a702d3833dcdb115465827b2820cdef8a0a38-modified -X github.com/prometheus/common/version.BuildUser=euroflow" \
    -o alertmanager ./cmd/alertmanager \
    && go build -mod=readonly -trimpath \
    -ldflags="-s -w -X github.com/prometheus/common/version.Version=0.35.1 -X github.com/prometheus/common/version.Branch=euroflow-patched -X github.com/prometheus/common/version.Revision=cc2a702d3833dcdb115465827b2820cdef8a0a38-modified -X github.com/prometheus/common/version.BuildUser=euroflow" \
    -o amtool ./cmd/amtool

RUN go test -mod=readonly -p 2 -timeout 15m ./...

RUN go version -m ./alertmanager \
    && go version -m ./amtool \
    && ./alertmanager --version \
    && ./amtool --version

FROM scratch

COPY --from=builder /etc/ssl/certs/ca-certificates.crt /etc/ssl/certs/
COPY --from=builder /src/alertmanager /bin/alertmanager
COPY --from=builder /src/amtool /bin/amtool

USER 65534:65534

EXPOSE 9093

ENTRYPOINT ["/bin/alertmanager"]