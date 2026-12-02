# CPM Wheel 1.9.3 — Ângulo e inércia na tela

Versões: NeoForge 1.21.1 (`neoforge/build/libs/cpmwheel-1.9.3.jar`) e Forge 1.20.1 (`forge/build/libs/cpmwheel-1.9.3.jar`).
A configuração passa para a versão 30. A migração deixa os dois efeitos **desligados**. A força, quando você liga, começa em 35%.

## O que mudou
Os painéis desenhados na tela (a roda radial, a roda do editor, a lista do que está ativo, os avisos de gatilho, o marcador dos olhos e o marcador de olhar) podem:

- **Ângulo na tela**: cada painel inclina em perspectiva conforme o lugar onde fica. No meio da tela ele continua de frente. Quanto mais para o canto, mais ele deita, e a borda de fora fica um pouco menor.
- **Inércia do movimento**: o painel atrasa um pouco quando você olha, anda, pula ou para, e depois assenta no lugar. Andar em velocidade constante volta ao repouso (não fica torto o tempo todo). Não balança para os dois lados e não treme.

Isso é só o desenho na tela. A física do modelo (Live2D, pendurado, mãos) não muda.

## Onde ligar
Configurações → HUD → **Movimento na tela**:

- **Ângulo na tela** (padrão OFF) e **Força do ângulo** (0–100%, padrão 35%).
- **Inércia do movimento** (padrão OFF) e **Força da inércia** (0–100%, padrão 35%).

Com os dois desligados, o visual é o de antes e não há custo extra no quadro.

## Arrastar
O clique usa o inverso da mesma inclinação. No editor da roda, o slot sob o cursor continua sendo o que você vê. No modo de mover o HUD, a caixa acompanha o painel e o arraste não solta enquanto a inércia mexe.

## Proteções
- Teleporte, renascer ou um giro enorme num quadro só: recomeça do repouso, sem tranco.
- Pausa longa (alt-tab): não dá um impulso.
- A conta é a mesma em 20 fps e em 60 fps.

## Testes
- `tools/HudMotionMathCheck.java`: 25 verificações (ângulo no centro e nos cantos, trapézio, o clique volta no pixel desenhado, olhar, andar, parar, pular, aterrissar, sem balanço, sem tremer, 20 fps ≈ 60 fps).
