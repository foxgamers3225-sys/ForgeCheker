# ForjaCheck

Mod obrigatório do servidor **A Forja** (Minecraft **1.21.11**, Fabric).
Ele complementa o anticheat do servidor: ao entrar, informa à staff quais mods e
resource packs estão ativos no seu Minecraft. Este é o código completo do mod,
aberto para qualquer um conferir.

## O que ele faz

- Pede ao Fabric Loader a lista de mods carregados no jogo (nome, id, versão,
  nome do arquivo e sha1 do `.jar`) e a lista de resource packs ativos.
- Envia essa lista ao servidor quando você entra.
- Observa os pacotes sensíveis que o jogo manda ao servidor (ataque, movimento,
  mineração, inventário, interação) e verifica **quem pediu o envio**. Se foi você
  (clicou, andou, minerou), nada acontece. Se foi outro mod agindo sozinho
  (ex.: KillAura, Nuker), ele avisa o servidor: "mod X mandou N pacotes de ataque".
  Ele não lê o conteúdo das suas conversas nem nada fora desses pacotes do jogo.
- Informa quais partes sensíveis do jogo cada mod modifica (combate, movimento,
  rede, mira, renderização de blocos).
- Responde ao **desafio de integridade** do servidor: um número aleatório que o
  mod combina com os bytes do próprio arquivo (SHA-256). Assim o servidor sabe que
  o seu ForjaCheck é o oficial, sem nenhuma alteração.

## O que ele NÃO faz

- Não lê nenhuma pasta ou arquivo do seu PC fora dos mods carregados pelo Minecraft.
- Não lê senhas, fotos, documentos ou outros programas.
- Não envia nada para nenhum lugar além do servidor em que você está jogando.
- Não altera o jogo nem pesa no FPS.

Todo o código está em [`mod/src`](mod/src/main/java/com/aforja/check/): `ForjaCheckClient.java`
(lista e integridade), `BehaviorMonitor.java` (comportamento) e `mixin/ClientConnectionMixin.java`
(o único ponto onde o mod se conecta ao jogo) e `InfoScreen.java` (a tela de explicação).

## Dentro do jogo

Na tela inicial do Minecraft aparece um botão **⚒** ao lado do **Multijogador**.
Ele abre uma tela explicando o que o mod envia, o que ele não faz e o link para este código.

## Como conferir se o seu arquivo é o original

Cada versão publicada em **Releases** vem com o `SHA256SUMS.txt`.
Se um único byte do arquivo mudar, o código muda inteiro.

No Windows, abra o cmd na pasta do arquivo e rode:

```
certutil -hashfile ForjaCheck-1.3.0.jar SHA256
```

O resultado tem que ser **igual** ao do `SHA256SUMS.txt` da Release.
Se for diferente, apague o arquivo e baixe de novo pela Release oficial.

> Baixe o ForjaCheck **somente** pela Release deste repositório ou pelo anúncio
> oficial do Discord da A Forja. A staff nunca manda o mod por mensagem privada.

## Instalação

1. Instale o [Fabric Loader](https://fabricmc.net/use/) para o Minecraft 1.21.11.
2. Coloque na pasta `mods` o `ForjaCheck-x.x.x.jar` e o [Fabric API](https://modrinth.com/mod/fabric-api).
3. Entre no servidor.

## Compilar você mesmo

```
cd mod
gradlew.bat build        (Windows)
./gradlew build          (Linux/Mac)
```

O jar sai em `mod/build/libs/`. O build é reproduzível: o mesmo código gera o mesmo jar.
As versões oficiais são compiladas pelo GitHub Actions (aba **Actions**), à vista de todos.

## Licença

Todos os direitos reservados - A Forja. O código é público para transparência:
pode ler e compilar para conferir, mas não pode redistribuir versões modificadas.
