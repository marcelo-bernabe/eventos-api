#!/bin/bash
# Prepara una EC2 Amazon Linux 2023 para el despliegue:
#   - instala Docker y amazon-efs-utils
#   - monta el EFS en /mnt/efs (persistente en /etc/fstab)
#   - crea /mnt/efs/tickets (volumen del contenedor en /app/efs)
#
# Uso (en la EC2):  bash setup-ec2.sh fs-0123456789abcdef0
set -euo pipefail

EFS_ID="${1:?Uso: bash setup-ec2.sh <ID del EFS, ej. fs-0123456789abcdef0>}"

echo ">> Instalando Docker y amazon-efs-utils"
sudo dnf install -y docker amazon-efs-utils
sudo systemctl enable --now docker
sudo usermod -aG docker "$USER"

echo ">> Montando EFS $EFS_ID en /mnt/efs"
sudo mkdir -p /mnt/efs
if ! grep -q "^$EFS_ID:/ /mnt/efs " /etc/fstab; then
  echo "$EFS_ID:/ /mnt/efs efs _netdev,tls 0 0" | sudo tee -a /etc/fstab
fi
if ! mountpoint -q /mnt/efs; then
  sudo mount /mnt/efs
fi
sudo mkdir -p /mnt/efs/tickets

echo ">> Listo"
df -h /mnt/efs
echo
echo "Siguientes pasos:"
echo "  1) Crear ~/eventos.env (ver eventos.env.example)"
echo "  2) Copiar el wallet de Oracle a ~/wallet"
echo "  3) Hacer push a main para que GitHub Actions despliegue"
