#!/bin/sh
# Hosts such as Render give postgresql://user:password@host/name. Java wants jdbc:postgresql://host/name.
case "$DATABASE_URL" in
  postgres://*|postgresql://*) export DATABASE_URL="jdbc:postgresql://${DATABASE_URL#*@}" ;;
esac
exec java -XX:SharedArchiveFile=classes.jsa -Xlog:cds=off -Xlog:cds+dynamic=off -jar localpulse.jar
