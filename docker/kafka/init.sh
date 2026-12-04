#!/usr/bin/env bash
set -euo pipefail
for topic in aiex.notifications.lifecycle.v1 aiex.notifications.consultations.v1 aiex.notifications.moderation.v1; do
  for name in "$topic" "$topic.DLT"; do
    /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka-1:9092,kafka-2:9092,kafka-3:9092 --create --if-not-exists --topic "$name" --partitions 3 --replication-factor 3 --config min.insync.replicas=2
  done
done
